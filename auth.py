import uuid

from flask import Blueprint, redirect, request, session, url_for

from config import AUTHORITY, REDIRECT_URI, SCOPES
from sync import start_sync
from tokens import APPS, msal_app
from webhooks import on_sign_in

bp = Blueprint("auth", __name__)


@bp.route("/login")
def login():
    session["state"] = str(uuid.uuid4())
    url = msal_app().get_authorization_request_url(
        SCOPES, state=session["state"], redirect_uri=REDIRECT_URI
    )
    return redirect(url)


@bp.route("/getAToken")
def authorized():
    if request.args.get("state") != session.get("state"):
        return "State mismatch", 400
    if "error" in request.args:
        return f"Login failed: {request.args.get('error_description')}", 400
    app = msal_app()
    result = app.acquire_token_by_authorization_code(
        request.args["code"], scopes=SCOPES, redirect_uri=REDIRECT_URI
    )
    if "access_token" not in result:
        return f"Token error: {result.get('error_description')}", 400

    claims = result.get("id_token_claims", {})
    session["user"] = claims.get("name") or claims.get("preferred_username")
    APPS[session["user"]] = app
    on_sign_in(session["user"], result["access_token"])
    start_sync(session["user"], result["access_token"])
    return redirect(url_for("inbox.index"))


@bp.route("/logout")
def logout():
    session.clear()
    return redirect(
        f"{AUTHORITY}/oauth2/v2.0/logout?post_logout_redirect_uri={REDIRECT_URI.rsplit('/', 1)[0]}/"
    )
