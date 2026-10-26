import os
import uuid

import msal
import requests
from dotenv import load_dotenv
from flask import Flask, redirect, request, session, url_for

load_dotenv()

CLIENT_ID = os.environ["CLIENT_ID"]
CLIENT_SECRET = os.environ["CLIENT_SECRET"]
TENANT_ID = os.environ["TENANT_ID"]
AUTHORITY = f"https://login.microsoftonline.com/{TENANT_ID}"
REDIRECT_URI = "http://localhost:8000/getAToken"
SCOPES = ["User.Read", "Mail.Read"]
GRAPH = "https://graph.microsoft.com/v1.0"

app = Flask(__name__)
app.secret_key = os.environ.get("SECRET_KEY", "dev-only-change-me")


def msal_app():
    return msal.ConfidentialClientApplication(
        CLIENT_ID, authority=AUTHORITY, client_credential=CLIENT_SECRET
    )


@app.route("/")
def index():
    user = session.get("user")
    if not user:
        return '<h1>Not signed in</h1><a href="/login">Sign in with Microsoft</a>'
    mails = session.get("mails", [])
    items = "".join(f"<li>{m}</li>" for m in mails)
    return (
        f"<h1>Hello, {user}</h1>"
        f"<h3>Latest Outlook messages</h3><ul>{items}</ul>"
        '<a href="/logout">Sign out</a>'
    )


@app.route("/login")
def login():
    session["state"] = str(uuid.uuid4())
    url = msal_app().get_authorization_request_url(
        SCOPES, state=session["state"], redirect_uri=REDIRECT_URI
    )
    return redirect(url)


@app.route("/getAToken")
def authorized():
    if request.args.get("state") != session.get("state"):
        print(request.args.get("state"))
        print("\n")
        print(session.get("state"))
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

    headers = {"Authorization": f"Bearer {result['access_token']}"}
    msgs = requests.get(
        f"{GRAPH}/me/messages?$top=5&$select=subject", headers=headers
    ).json()
    session["mails"] = [m.get("subject", "(no subject)") for m in msgs.get("value", [])]
    return redirect(url_for("index"))


@app.route("/logout")
def logout():
    session.clear()
    return redirect(
        f"{AUTHORITY}/oauth2/v2.0/logout?post_logout_redirect_uri=http://localhost:8000/"
    )


if __name__ == "__main__":
    app.run(port=8000, debug=True)
