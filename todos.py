from urllib.parse import quote

from flask import Blueprint, redirect, session, url_for

from ai import draft_reply
from database import db, our_company
from sync import get_message
from tokens import user_token
from ui import esc

bp = Blueprint("todos", __name__)


def todo_section(user):
    with db() as conn:
        rows = conn.execute(
            "SELECT id, subject, reason, rank, message_id FROM todos "
            "WHERE user_name = %s AND status = 'open' ORDER BY rank NULLS LAST, id",
            (user,),
        ).fetchall()
    if not rows:
        return '<h3>To do</h3><p class="muted">Nothing needs a reply.</p>'
    items = "".join(
        '<div class="card todo">'
        f'<div><span class="tag">#{rank}</span>'
        f'<button class="linkbtn" data-open="/mail/{quote(mid, safe="")}">{esc(subject)}</button>'
        f'<p>{esc(reason or "")}</p></div>'
        '<div class="actions">'
        f'<button class="icon draft" data-open="/todo/{tid}/draft" title="Draft reply">Draft</button>'
        f'<form method="post" action="/todo/{tid}/done"><button class="icon ok" title="Done">&#10003;</button></form>'
        f'<form method="post" action="/todo/{tid}/dismissed"><button class="icon no" title="Dismiss">&#10007;</button></form>'
        '</div></div>'
        for tid, subject, reason, rank, mid in rows
    )
    return f"<h3>To do</h3>{items}"


@bp.route("/todo/<int:todo_id>/<status>", methods=["POST"])
def set_status(todo_id, status):
    if session.get("user") and status in ("done", "dismissed"):
        with db() as conn:
            if status == "dismissed":
                conn.execute(
                    "DELETE FROM todos WHERE id = %s AND user_name = %s", (todo_id, session["user"])
                )
            else:
                conn.execute(
                    "UPDATE todos SET status = 'done' WHERE id = %s AND user_name = %s",
                    (todo_id, session["user"]),
                )
    return redirect(url_for("inbox.index"))


@bp.route("/todo/<int:todo_id>/draft")
def draft(todo_id):
    user = session.get("user")
    with db() as conn:
        row = conn.execute(
            "SELECT message_id FROM todos WHERE id = %s AND user_name = %s", (todo_id, user)
        ).fetchone()
    token = user_token(user) if user else None
    if not token:
        return '<p class="muted">Sign in again to draft replies.</p>'
    if not row:
        return '<p class="muted">This todo is no longer available.</p>'
    msg = get_message(token, row[0])
    text = draft_reply(msg.get("subject"), msg["body"]["content"], our_company())
    return (
        '<h2>Draft reply</h2><p class="muted">Not sent. Check it, then copy it into Outlook.</p>'
        f'<textarea rows="12">{esc(text)}</textarea>'
        '<p><button type="button" data-close>Close</button></p>'
    )
