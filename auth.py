import uuid

import msal
from flask import Blueprint, redirect, request, session, url_for

from config import AUTHORITY, CLIENT_ID, CLIENT_SECRET, REDIRECT_URI, SCOPES
from inbox import load_latest_mails

bp = Blueprint("auth", __name__)


def msal_app():
    return msal.ConfidentialClientApplication(
        CLIENT_ID, authority=AUTHORITY, client_credential=CLIENT_SECRET
    )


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
    result = msal_app().acquire_token_by_authorization_code(
        request.args["code"], scopes=SCOPES, redirect_uri=REDIRECT_URI
    )
    if "access_token" not in result:
        return f"Token error: {result.get('error_description')}", 400

    claims = result.get("id_token_claims", {})
    session["user"] = claims.get("name") or claims.get("preferred_username")
    session["mails"] = load_latest_mails(result["access_token"])
    return redirect(url_for("inbox.index"))


@bp.route("/logout")
def logout():
    session.clear()
    return redirect(
        f"{AUTHORITY}/oauth2/v2.0/logout?post_logout_redirect_uri=http://localhost:8000/"
    )
