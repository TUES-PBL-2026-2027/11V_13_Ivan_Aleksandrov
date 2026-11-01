from urllib.parse import quote

import requests
from flask import Blueprint, redirect, request, session, url_for
from flask_limiter import Limiter
from flask_limiter.util import get_remote_address

from ai import ask, classify_mail, extract_invoice, extract_load
from config import GRAPH
from database import db, known_companies, our_company, set_our_company
from ui import esc, page

bp = Blueprint("inbox", __name__)
limiter = Limiter(key_func=lambda: session.get("user") or get_remote_address())

EXTRACTIONS = {}  # mail id -> {"subject", "kind", ...extracted fields} (memory only)


def load_latest_mails(token):
    """Fetch the latest 5 emails in full, classify each, and extract its details."""
    headers = {
        "Authorization": f"Bearer {token}",
        "Prefer": 'outlook.body-content-type="text"',
    }
    msgs = requests.get(
        f"{GRAPH}/me/messages?$top=5&$select=id,subject,body", headers=headers
    ).json()
    companies = known_companies()
    ours = our_company()
    mails = []
    for m in msgs.get("value", []):
        subject = m.get("subject", "(no subject)")
        body = m["body"]["content"]
        if m["id"] not in EXTRACTIONS:  # skip Claude calls for emails already processed
            kind = classify_mail(subject, body, companies, ours)
            ext = {"subject": subject, "kind": kind}
            if kind == "invoice":
                ext.update(extract_invoice(subject, body, companies, ours))
            elif kind == "load":
                ext.update(extract_load(subject, body, companies, ours))
            EXTRACTIONS[m["id"]] = ext
        mails.append({"id": m["id"], "subject": subject, "preview": body[:200],
                      "kind": EXTRACTIONS[m["id"]]["kind"]})
    return mails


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


def saved_page():
    return page('<div class="card"><h2>Saved</h2></div><a href="/">&larr; Back</a>')


@bp.route("/")
def index():
    user = session.get("user")
    if not user:
        return page(
            '<div class="card"><h1>FreightBrain</h1>'
            '<p><a href="/login">Sign in with Microsoft</a></p></div>'
        )
    cards = "".join(
        f'<div class="card"><a class="subject" href="/mail/{quote(m["id"], safe="")}">'
        f'{esc(m["subject"])}</a><span class="tag">{esc(m["kind"])}</span>'
        f'<p>{esc(m["preview"])}</p></div>'
        for m in session.get("mails", [])
    ) or '<p class="muted">No emails.</p>'
    ours = our_company()
    open_dialog = "document.getElementById('company-dialog').showModal()"
    dialog = (
        '<dialog id="company-dialog"><form method="post" action="/settings/company">'
        '<h2>Our company name</h2>'
        f'<label>Name<input name="name" value="{esc(ours or "")}" required></label>'
        '<button>Save</button></form></dialog>'
        f'<script>{"" if ours else open_dialog}</script>'
    )
    return page(
        f'<div class="topbar"><h1>Hello, {esc(user)}</h1><a href="/logout">Sign out</a></div>'
        f'<p class="muted">Our company: {esc(ours or "not set")} '
        f'<button type="button" onclick="{open_dialog}">Change</button></p>'
        '<h3>Latest Outlook messages</h3>'
        f"{cards}"
        '<h3>Ask AI</h3><form method="post" action="/prompt">'
        '<textarea name="prompt" rows="4"></textarea>'
        '<button>Send</button></form>'
        f"{dialog}"
    )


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


@bp.route("/mail/<path:mail_id>")
def mail(mail_id):
    ext = EXTRACTIONS.get(mail_id)
    if not session.get("user") or not ext:
        return redirect(url_for("inbox.index"))
    header = f'<p><a href="/">&larr; Back</a></p><h2>{esc(ext["subject"])}</h2>'
    if ext["kind"] == "unrelated":
        return page(header + '<p class="muted">Not an invoice or a load, nothing to save.</p>')

    companies = known_companies()
    company = ext.get("company") or ""
    is_new = company.lower() not in {c.lower() for c in companies}
    new_block = (
        '<fieldset><legend class="muted">New company, will be registered</legend>'
        f'<label>Register as<input name="new_company" value="{esc(company)}"></label></fieldset>'
        if is_new else ""
    )
    company_input = f'<label>Company<input name="company" value="{esc(company)}"></label>'
    if ext["kind"] == "invoice":
        amount = "" if ext["amount"] is None else esc(ext["amount"])
        fields = f'<label>Amount<input name="amount" type="number" step="0.01" value="{amount}"></label>'
        action = "/save"
    else:
        fields = (
            f'<label>Origin<input name="origin" value="{esc(ext.get("origin") or "")}"></label>'
            f'<label>Destination<input name="destination" value="{esc(ext.get("destination") or "")}"></label>'
            f'<label>Load (kg)<input name="load" type="number" step="0.01" '
            f'value="{esc(ext["load"]) if ext.get("load") is not None else ""}"></label>'
        )
        action = "/save-load"
    return page(
        header
        + f'<form method="post" action="{action}">{company_input}{fields}{new_block}'
        '<button>OK</button></form>'
    )


@bp.route("/save", methods=["POST"])
def save():
    if not session.get("user"):
        return redirect(url_for("inbox.index"))
    amount = request.form.get("amount") or None
    with db() as conn:
        company_id = company_id_from_form(conn)
        if company_id is None:
            return "Company name is required", 400
        conn.execute(
            "INSERT INTO invoices (company_id, amount) VALUES (%s, %s)", (company_id, amount)
        )
    return saved_page()


@bp.route("/save-load", methods=["POST"])
def save_load():
    if not session.get("user"):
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
    return saved_page()
