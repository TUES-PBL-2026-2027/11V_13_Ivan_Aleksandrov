import logging
import threading
import time
from datetime import datetime, timedelta, timezone

import requests
from flask import Blueprint, Response, request

from config import GRAPH, GRAPH_CLIENT_STATE, NOTIFICATION_URL
from database import db, get_setting, set_setting
from onedrive import SYNC_LOCK, sync_files
from sync import start_sync
from tokens import APPS, user_token

bp = Blueprint("webhooks", __name__)

RESOURCES = [
    ("me/mailFolders('inbox')/messages", "created"),
    ("me/mailFolders('sentitems')/messages", "created"),
    ("me/drive/root", "updated"),
]
LIFETIME = timedelta(days=2)  # mail subscriptions must be under ~3 days
DEBOUNCE = 7  # seconds to collect a burst of notifications before syncing
SAFETY_EVERY = 6 * 3600

_lock = threading.Lock()
_pending = {}  # user -> {"mail", "files"} waiting to be synced (memory only)
_timers = {}  # user -> debounce timer (memory only)


def _iso(dt):
    return dt.isoformat(timespec="seconds").replace("+00:00", "Z")


def _headers(token):
    return {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}


def create_subscriptions(user, token):
    """Replace this user's subscriptions with fresh ones for inbox, sent items and files."""
    if not (NOTIFICATION_URL and GRAPH_CLIENT_STATE):
        logging.warning("NOTIFICATION_URL or GRAPH_CLIENT_STATE not set: no webhooks created")
        return
    with db() as conn:
        conn.execute("DELETE FROM subscriptions WHERE user_name = %s", (user,))
    expires = _iso(datetime.now(timezone.utc) + LIFETIME)
    for resource, change in RESOURCES:
        res = requests.post(f"{GRAPH}/subscriptions", headers=_headers(token), json={
            "changeType": change,
            "notificationUrl": NOTIFICATION_URL,
            "resource": resource,
            "expirationDateTime": expires,
            "clientState": GRAPH_CLIENT_STATE,
        })
        if res.status_code != 201:
            logging.warning("Subscription for %s failed: %s %s", resource, res.status_code, res.text[:300])
            continue
        sub = res.json()
        with db() as conn:
            conn.execute(
                "INSERT INTO subscriptions (id, user_name, resource, expires_at) VALUES (%s, %s, %s, %s)",
                (sub["id"], user, resource, sub["expirationDateTime"]),
            )


def on_sign_in(user, token):
    """Create subscriptions, and run a file sync if the server missed notifications while the user was away."""
    threading.Thread(target=_sign_in_work, args=(user, token), daemon=True).start()


def _sign_in_work(user, token):
    create_subscriptions(user, token)
    if take_needs_sync(user):
        _files(user, token)


def take_needs_sync(user):
    key = f"needs_sync:{user}"
    flagged = bool(get_setting(key))
    if flagged:
        set_setting(key, "")
    return flagged


@bp.route("/graph/notifications", methods=["POST"])
def notifications():
    token = request.args.get("validationToken")
    if token:  # Graph's check when a subscription is created: echo it back as plain text
        return Response(token, mimetype="text/plain")
    items = (request.get_json(silent=True) or {}).get("value", [])
    threading.Thread(target=_handle, args=(items,), daemon=True).start()
    return "", 202  # answer straight away; Graph expects a reply within 3 seconds


def _handle(items):
    for item in items:
        if item.get("clientState") != GRAPH_CLIENT_STATE:
            continue
        with db() as conn:
            row = conn.execute(
                "SELECT user_name, resource FROM subscriptions WHERE id = %s", (item.get("subscriptionId"),)
            ).fetchone()
        if row:
            user, resource = row
            _queue(user, "mail" if "messages" in resource else "files")


def _queue(user, kind):
    """Collect notifications for a few seconds, then sync the user once."""
    with _lock:
        _pending.setdefault(user, set()).add(kind)
        if user not in _timers:
            timer = threading.Timer(DEBOUNCE, _fire, args=(user,))
            timer.daemon = True
            _timers[user] = timer
            timer.start()


def _fire(user):
    with _lock:
        kinds = _pending.pop(user, set())
        _timers.pop(user, None)
    token = user_token(user)
    if not token:  # signed out or server restarted: sync at the next sign-in instead
        set_setting(f"needs_sync:{user}", "1")
        return
    if "mail" in kinds:
        start_sync(user, token)
    if "files" in kinds:
        _files(user, token)


def _files(user, token):
    try:
        with SYNC_LOCK:
            sync_files(user, token)
    except Exception:
        logging.exception("file sync failed for %s", user)


def renew_subscriptions():
    """Extend subscriptions that expire within 12 hours. Drop the ones that can't be renewed."""
    soon = datetime.now(timezone.utc) + timedelta(hours=12)
    with db() as conn:
        rows = conn.execute(
            "SELECT id, user_name FROM subscriptions WHERE expires_at < %s", (soon,)
        ).fetchall()
    for sid, user in rows:
        token = user_token(user)
        res = None
        if token:
            res = requests.patch(f"{GRAPH}/subscriptions/{sid}", headers=_headers(token),
                                 json={"expirationDateTime": _iso(datetime.now(timezone.utc) + LIFETIME)})
        with db() as conn:
            if res is not None and res.status_code == 200:
                conn.execute("UPDATE subscriptions SET expires_at = %s WHERE id = %s",
                             (res.json()["expirationDateTime"], sid))
            else:  # missing token or Graph refused: recreate at the next sign-in
                conn.execute("DELETE FROM subscriptions WHERE id = %s", (sid,))


def _scheduler():
    hours = 0
    while True:
        time.sleep(3600)
        hours += 1
        try:
            renew_subscriptions()
            if hours % 6 == 0:  # safety net in case a notification was lost
                for user in list(APPS):
                    token = user_token(user)
                    if token:
                        start_sync(user, token)
                        _files(user, token)
        except Exception:
            logging.exception("webhook scheduler step failed")


def start_scheduler():
    threading.Thread(target=_scheduler, daemon=True).start()
