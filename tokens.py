import msal

from config import AUTHORITY, CLIENT_ID, CLIENT_SECRET, SCOPES

APPS = {}  # user name -> msal app holding that user's token cache (memory only)


def msal_app():
    return msal.ConfidentialClientApplication(
        CLIENT_ID, authority=AUTHORITY, client_credential=CLIENT_SECRET
    )


def user_token(user):
    """Return a fresh Graph access token for a signed-in user, or None."""
    app = APPS.get(user)
    accounts = app.get_accounts() if app else []
    if not accounts:
        return None
    result = app.acquire_token_silent(SCOPES, account=accounts[0])
    return result.get("access_token") if result else None
