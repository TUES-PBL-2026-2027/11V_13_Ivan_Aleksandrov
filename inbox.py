from flask import Blueprint, redirect, render_template, request, session, url_for
from psycopg.types.json import Jsonb

from database import db, known_companies
from shell import login_required
from sync import EXTRACTIONS, MAILS, SYNCING, get_message, get_replies
from todos import open_todos
from tokens import user_token

bp = Blueprint("inbox", __name__)


@bp.route("/")
@login_required
def index():
    user = session["user"]
    return render_template(
        "mail.html", mails=MAILS.get(user, []), todos=open_todos(user),
        loading=user in SYNCING and not MAILS.get(user),
    )


@bp.route("/mail/<path:mail_id>")
def mail(mail_id):
    user = session.get("user")
    token = user_token(user) if user else None
    if not token:
        return render_template("message.html", text="Sign in again to read this email.")
    msg = get_message(token, mail_id)
    vals = dict(EXTRACTIONS.get(mail_id, {}))
    with db() as conn:
        row = conn.execute(
            "SELECT data, kind FROM pending_confirmations WHERE user_name = %s AND message_id = %s",
            (user, mail_id),
        ).fetchone()
    if row:  # a previously ignored confirmation: show what the forwarder entered
        vals = {**vals, **row[0], "kind": row[1]}
    vals = {k: v for k, v in vals.items() if v is not None}  # missing values render as empty inputs
    known = {c.lower() for c in known_companies()}
    return render_template(
        "mail_view.html", mail_id=mail_id, subject=msg.get("subject"), body=msg["body"]["content"],
        replies=get_replies(token, msg.get("conversationId")), vals=vals,
        is_new=vals.get("company", "").lower() not in known,
    )


@bp.route("/pending")
def pending_list():
    with db() as conn:
        rows = conn.execute(
            "SELECT message_id, subject, kind FROM pending_confirmations WHERE user_name = %s ORDER BY id",
            (session.get("user"),),
        ).fetchall()
    return render_template("pending.html", rows=rows)


@bp.route("/pending/<path:mail_id>", methods=["POST"])
def save_pending(mail_id):
    """Called when the confirmation dialog is closed without OK: keep what was entered for later."""
    user = session.get("user")
    kind = request.form.get("kind")
    if not user or kind not in ("invoice", "load"):
        return "", 204
    data = {k: v for k, v in request.form.items() if k not in ("mail_id", "kind")}
    subject = EXTRACTIONS.get(mail_id, {}).get("subject")
    with db() as conn:
        conn.execute(
            "INSERT INTO pending_confirmations (user_name, message_id, subject, kind, data) "
            "VALUES (%s, %s, %s, %s, %s) "
            "ON CONFLICT (user_name, message_id) DO UPDATE SET data = EXCLUDED.data, kind = EXCLUDED.kind",
            (user, mail_id, subject, kind, Jsonb(data)),
        )
    return "", 204


def company_id_from_form(conn):
    """Return the id of the company in the form, registering it if new. None if no name given."""
    company = request.form["company"].strip()
    row = conn.execute(
        "SELECT id FROM companies WHERE lower(name) = lower(%s)", (company,)
    ).fetchone()
    if row:
        return row[0]
    name = request.form.get("new_company", "").strip() or company
    if not name:
        return None
    return conn.execute(
        "INSERT INTO companies (name) VALUES (%s) RETURNING id", (name,)
    ).fetchone()[0]


def clear_pending(conn, user):
    conn.execute(
        "DELETE FROM pending_confirmations WHERE user_name = %s AND message_id = %s",
        (user, request.form.get("mail_id")),
    )


@bp.route("/save", methods=["POST"])
def save():
    user = session.get("user")
    if not user:
        return redirect(url_for("inbox.index"))
    amount = request.form.get("amount") or None
    with db() as conn:
        company_id = company_id_from_form(conn)
        if company_id is None:
            return "Company name is required", 400
        conn.execute(
            "INSERT INTO invoices (company_id, amount) VALUES (%s, %s)", (company_id, amount)
        )
        clear_pending(conn, user)
    return render_template("saved.html")


@bp.route("/save-load", methods=["POST"])
def save_load():
    user = session.get("user")
    if not user:
        return redirect(url_for("inbox.index"))
    origin = request.form.get("origin", "").strip() or None
    destination = request.form.get("destination", "").strip() or None
    load = request.form.get("load") or None
    with db() as conn:
        company_id = company_id_from_form(conn)
        if company_id is None:
            return "Company name is required", 400
        conn.execute(
            'INSERT INTO routes (company_id, origin, destination, "load") VALUES (%s, %s, %s, %s)',
            (company_id, origin, destination, load),
        )
        clear_pending(conn, user)
    return render_template("saved.html")
