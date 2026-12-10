"""The app frame shared by all tabs: sign-in guard, top bar data, company setting and AI chat."""
from functools import wraps

from flask import Blueprint, redirect, render_template, request, session, url_for
from flask_limiter import Limiter
from flask_limiter.util import get_remote_address

from ai import ask
from database import db, our_company, set_our_company
from tokens import user_token

bp = Blueprint("shell", __name__)
limiter = Limiter(key_func=lambda: session.get("user") or get_remote_address())


def login_required(view):
    """For full pages: show the sign-in page unless we hold a token for the user."""
    @wraps(view)
    def wrapped(*args, **kwargs):
        user = session.get("user")
        if user and user_token(user):
            return view(*args, **kwargs)
        # a session without a token means the server restarted and lost the token and mail
        message = "The server restarted. Please sign in again." if user else None
        session.clear()
        return render_template("login.html", message=message)
    return wrapped


def pending_count():
    with db() as conn:
        return conn.execute(
            "SELECT count(*) FROM pending_confirmations WHERE user_name = %s", (session["user"],)
        ).fetchone()[0]


@bp.app_context_processor
def frame_helpers():
    return {"our_company": our_company, "pending_count": pending_count}  # only app.html calls them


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
    return render_template("chat_reply.html", reply=ask(request.form["prompt"]))
