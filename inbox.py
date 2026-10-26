from urllib.parse import quote

import requests
from flask import Blueprint, redirect, request, session, url_for

from ai import ask, extract_invoice
from config import GRAPH
from database import db, known_companies
from ui import esc, page

bp = Blueprint("inbox", __name__)

EXTRACTIONS = {}  # mail id -> {"subject", "company", "amount"} (memory only)


def load_latest_mails(token):
    """Fetch the latest 5 emails in full and extract invoice details for each."""
    headers = {
        "Authorization": f"Bearer {token}",
        "Prefer": 'outlook.body-content-type="text"',
    }
    msgs = requests.get(
        f"{GRAPH}/me/messages?$top=5&$select=id,subject,body", headers=headers
    ).json()
    companies = known_companies()
    mails = []
    for m in msgs.get("value", []):
        subject = m.get("subject", "(no subject)")
        body = m["body"]["content"]
        EXTRACTIONS[m["id"]] = {"subject": subject, **extract_invoice(subject, body, companies)}
        mails.append({"id": m["id"], "subject": subject, "preview": body[:200]})
    return mails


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
        f'{esc(m["subject"])}</a><p>{esc(m["preview"])}</p></div>'
        for m in session.get("mails", [])
    ) or '<p class="muted">No emails.</p>'
    return page(
        f'<div class="topbar"><h1>Hello, {esc(user)}</h1><a href="/logout">Sign out</a></div>'
        '<h3>Latest Outlook messages</h3>'
        f"{cards}"
        '<h3>Ask AI</h3><form method="post" action="/prompt">'
        '<textarea name="prompt" rows="4"></textarea>'
        '<button>Send</button></form>'
    )


@bp.route("/prompt", methods=["POST"])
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
    companies = known_companies()
    company = ext["company"] or ""
    amount = "" if ext["amount"] is None else esc(ext["amount"])
    is_new = company.lower() not in {c.lower() for c in companies}
    new_block = (
        '<fieldset><legend class="muted">New company, will be registered</legend>'
        f'<label>Register as<input name="new_company" value="{esc(company)}"></label></fieldset>'
        if is_new else ""
    )
    return page(
        '<p><a href="/">&larr; Back</a></p>'
        f'<h2>{esc(ext["subject"])}</h2>'
        '<form method="post" action="/save">'
        f'<label>Company<input name="company" value="{esc(company)}"></label>'
        f'<label>Amount<input name="amount" type="number" step="0.01" value="{amount}"></label>'
        f"{new_block}"
        '<button>OK</button></form>'
    )


@bp.route("/save", methods=["POST"])
def save():
    if not session.get("user"):
        return redirect(url_for("inbox.index"))
    company = request.form["company"].strip()
    amount = request.form.get("amount") or None
    with db() as conn:
        row = conn.execute(
            "SELECT id FROM companies WHERE lower(name) = lower(%s)", (company,)
        ).fetchone()
        if row:
            company_id = row[0]
        else:
            name = request.form.get("new_company", "").strip() or company
            if not name:
                return "Company name is required", 400
            company_id = conn.execute(
                "INSERT INTO companies (name) VALUES (%s) RETURNING id", (name,)
            ).fetchone()[0]
        conn.execute(
            "INSERT INTO invoices (company_id, amount) VALUES (%s, %s)", (company_id, amount)
        )
    return page('<div class="card"><h2>Saved</h2></div><a href="/">&larr; Back</a>')
