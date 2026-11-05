import time
from urllib.parse import quote

from flask import Blueprint, redirect, request, session, url_for
from flask_limiter import Limiter
from flask_limiter.util import get_remote_address
from psycopg.types.json import Jsonb

from ai import ask
from database import db, known_companies, our_company, set_our_company
from sync import EXTRACTIONS, MAILS, SYNCING, get_message, get_replies, start_sync
from todos import todo_section
from tokens import user_token
from ui import esc, page

bp = Blueprint("inbox", __name__)
limiter = Limiter(key_func=lambda: session.get("user") or get_remote_address())

SYNC_EVERY = 15 * 60
LAST_SYNC = {}  # user -> time of last sync (memory only)


@bp.route("/")
def index():
    user = session.get("user")
    if not user:
        return page(
            '<div class="card"><h1>FreightBrain</h1>'
            '<p><a href="/login">Sign in with Microsoft</a></p></div>'
        )
    token = user_token(user)
    if not token:  # server restarted: the browser session is still here but the token and mail are gone
        session.clear()
        return page(
            '<div class="card"><h1>FreightBrain</h1>'
            '<p class="muted">The server restarted. Please sign in again.</p>'
            '<p><a href="/login">Sign in with Microsoft</a></p></div>'
        )
    if time.time() - LAST_SYNC.get(user, 0) > SYNC_EVERY:
        LAST_SYNC[user] = time.time()
        start_sync(user, token)
    loading = user in SYNCING and not MAILS.get(user)
    if loading:
        cards = '<div class="card skeleton"><div class="bar w60"></div><div class="bar"></div></div>' * 4
        cards += '<p class="muted" data-loading>Loading emails…</p>'
    else:
        cards = "".join(
        '<div class="card">'
        f'<button class="linkbtn" data-open="/mail/{quote(m["id"], safe="")}">{esc(m["subject"])}</button>'
        f'<span class="tag">{esc(m["kind"])}</span>'
        f'<p>{esc(m["preview"])}</p></div>'
        for m in MAILS.get(user, [])
    ) or '<p class="muted">No emails.</p>'
    with db() as conn:
        pending = conn.execute(
            "SELECT count(*) FROM pending_confirmations WHERE user_name = %s", (user,)
        ).fetchone()[0]
    ours = our_company()
    open_company = "document.getElementById('company-dialog').showModal()"
    company_dialog = (
        '<dialog id="company-dialog"><form method="post" action="/settings/company">'
        '<h2>Our company name</h2>'
        f'<label>Name<input name="name" value="{esc(ours or "")}" required></label>'
        '<button>Save</button></form></dialog>'
        f'<script>{"" if ours else open_company}</script>'
    )
    return page(
        '<div class="topbar"><h1>Hello, ' + esc(user) + '</h1>'
        f'<span><button class="linkbtn" data-open="/files">Files</button> '
        f'<button class="linkbtn" data-open="/pending">Pending ({pending})</button> '
        '<a href="/logout">Sign out</a></span></div>'
        f'<p class="muted">Our company: {esc(ours or "not set")} '
        f'<button type="button" onclick="{open_company}">Change</button></p>'
        '<div class="layout">'
        f'<section><h3>Latest Outlook messages</h3>{cards}</section>'
        f'<aside>{todo_section(user)}</aside>'
        '</div>'
        '<h3>Ask AI</h3><form method="post" action="/prompt">'
        '<textarea name="prompt" rows="4"></textarea>'
        '<button>Send</button></form>'
        '<dialog id="main-dialog"><div id="dialog-body"></div></dialog>'
        f"{company_dialog}"
    )


def confirm_block(mail_id, vals):
    kind = vals.get("kind")
    if kind not in ("invoice", "load"):
        return '<p class="muted">Nothing to confirm for this email.</p>'

    def v(key):
        return esc(vals.get(key) if vals.get(key) is not None else "")

    companies = known_companies()
    company = vals.get("company") or ""
    is_new = company.lower() not in {c.lower() for c in companies}
    new_block = (
        '<fieldset><legend class="muted">New company, will be registered</legend>'
        f'<label>Register as<input name="new_company" value="{v("company")}"></label></fieldset>'
        if is_new else ""
    )
    company_input = f'<label>Company<input name="company" value="{v("company")}"></label>'
    if kind == "invoice":
        fields = f'<label>Amount<input name="amount" type="number" step="0.01" value="{v("amount")}"></label>'
        action = "/save"
    else:
        fields = (
            f'<label>Origin<input name="origin" value="{v("origin")}"></label>'
            f'<label>Destination<input name="destination" value="{v("destination")}"></label>'
            f'<label>Load (kg)<input name="load" type="number" step="0.01" value="{v("load")}"></label>'
        )
        action = "/save-load"
    return (
        '<h3>Confirm data</h3>'
        f'<form method="post" action="{action}" data-confirm data-mail="{esc(mail_id)}">'
        f'<input type="hidden" name="mail_id" value="{esc(mail_id)}">'
        f'<input type="hidden" name="kind" value="{kind}">'
        f'{company_input}{fields}{new_block}<button>OK</button></form>'
    )


@bp.route("/mail/<path:mail_id>")
def mail(mail_id):
    user = session.get("user")
    token = user_token(user) if user else None
    if not token:
        return '<p class="muted">Sign in again to read this email.</p>'
    msg = get_message(token, mail_id)
    replies = "".join(
        f'<div class="reply-box"><p class="muted">Our reply, {esc(r["sentDateTime"])}</p>'
        f'<div class="email-body">{esc(r["body"]["content"])}</div></div>'
        for r in get_replies(token, msg.get("conversationId"))
    )
    vals = dict(EXTRACTIONS.get(mail_id, {}))
    with db() as conn:
        row = conn.execute(
            "SELECT data, kind FROM pending_confirmations WHERE user_name = %s AND message_id = %s",
            (user, mail_id),
        ).fetchone()
    if row:  # a previously ignored confirmation: show what the forwarder entered
        vals = {**vals, **row[0], "kind": row[1]}
    return (
        '<div class="mail-layout">'
        f'<article><h2>{esc(msg.get("subject"))}</h2>'
        f'<div class="email-body">{esc(msg["body"]["content"])}</div>{replies}</article>'
        f'<aside class="confirm">{confirm_block(mail_id, vals)}</aside>'
        '</div>'
        '<p><button type="button" data-close>Close</button></p>'
    )


@bp.route("/pending")
def pending_list():
    user = session.get("user")
    with db() as conn:
        rows = conn.execute(
            "SELECT message_id, subject, kind FROM pending_confirmations WHERE user_name = %s ORDER BY id",
            (user,),
        ).fetchall()
    if not rows:
        body = '<p class="muted">Nothing waiting for confirmation.</p>'
    else:
        body = "".join(
            '<div class="card todo">'
            f'<div><b>{esc(subject or "(no subject)")}</b><span class="tag">{esc(kind)}</span></div>'
            f'<button class="icon ok" data-open="/mail/{quote(mid, safe="")}">Confirm</button></div>'
            for mid, subject, kind in rows
        )
    return f'<h2>Pending confirmation</h2>{body}<p><button type="button" data-close>Close</button></p>'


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


@bp.route("/settings/company", methods=["POST"])
def company_settings():
    if not session.get("user"):
        return redirect(url_for("inbox.index"))
    name = request.form["name"].strip()
    if name:
        set_our_company(name)
    return redirect(url_for("inbox.index"))


@bp.route("/prompt", methods=["POST"])
@limiter.limit("20 per hour")
def prompt():
    if not session.get("user"):
        return redirect(url_for("inbox.index"))
    reply = ask(request.form["prompt"])
    return page(
        f'<div class="card"><h2>Reply</h2><pre class="reply">{esc(reply)}</pre></div>'
        '<a href="/">&larr; Back</a>'
    )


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


def saved_page():
    return page('<div class="card"><h2>Saved</h2></div><a href="/">&larr; Back</a>')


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
    return saved_page()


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
    return saved_page()
