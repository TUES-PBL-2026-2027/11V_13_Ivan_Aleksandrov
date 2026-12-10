from flask import Blueprint, redirect, render_template, session, url_for

from ai import draft_reply
from database import db, our_company
from sync import get_message
from tokens import user_token

bp = Blueprint("todos", __name__)


def open_todos(user):
    with db() as conn:
        return conn.execute(
            "SELECT id, subject, reason, rank, message_id FROM todos "
            "WHERE user_name = %s AND status = 'open' ORDER BY rank NULLS LAST, id",
            (user,),
        ).fetchall()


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
        return render_template("message.html", text="Sign in again to draft replies.")
    if not row:
        return render_template("message.html", text="This todo is no longer available.")
    msg = get_message(token, row[0])
    text = draft_reply(msg.get("subject"), msg["body"]["content"], our_company())
    return render_template("draft.html", text=text)
