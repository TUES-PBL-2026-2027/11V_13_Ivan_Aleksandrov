import logging
import threading
import time
from datetime import datetime, timedelta, timezone
from urllib.parse import unquote, urlparse

import requests
from flask import Blueprint, session

from ai import analyze_file
from config import GRAPH
from database import db, get_setting, set_setting
from tokens import APPS, user_token
from ui import esc

bp = Blueprint("files", __name__)
SYNC_LOCK = threading.Lock()  # one sync at a time: scheduler and "Sync now" share it

INTERVAL = 15 * 60
MAX_BYTES = 2_000_000
BASELINE_DAYS = 7  # on first run, files older than this are recorded but not analysed
ANALYZABLE = (".pdf", ".txt", ".csv", ".md", ".json", ".xml")
DELTA_START = f"{GRAPH}/me/drive/root/delta"


def _changed_files(user, token):
    """Files changed since the last run, via OneDrive delta. Stores the delta link for next time."""
    key = f"onedrive_delta:{user}"
    url = get_setting(key) or DELTA_START
    headers = {"Authorization": f"Bearer {token}"}
    files, delta_link = [], None
    while url:
        page = requests.get(url, headers=headers).json()
        files += [i for i in page.get("value", []) if "file" in i or "deleted" in i]
        delta_link = page.get("@odata.deltaLink", delta_link)
        url = page.get("@odata.nextLink")
    set_setting(key, delta_link)
    return files


def _content(item, token):
    """Return (bytes, None) if the file can be read, else (None, reason)."""
    name = item["name"].lower()
    if not name.endswith(ANALYZABLE):
        return None, f"{name.rsplit('.', 1)[-1]} files are not read yet"
    if item.get("size", 0) > MAX_BYTES:
        return None, "file is larger than 2 MB"
    res = requests.get(f"{GRAPH}/me/drive/items/{item['id']}/content",
                       headers={"Authorization": f"Bearer {token}"})  # follows Graph's redirect to the file
    if res.status_code != 200:
        logging.warning("OneDrive content download failed for %s: %s %s", item["name"], res.status_code, res.text[:300])
        return None, f"download returned {res.status_code}"
    return res.content, None


def _analyse(item, token):
    data, reason = _content(item, token)
    if data is None:
        return item["name"].rsplit(".", 1)[-1].lower(), f"Not read: {reason}"
    result = analyze_file(item["name"], data)
    return result["type"], result["summary"]


def sync_files(user, token):
    first_run = get_setting(f"onedrive_delta:{user}") is None
    files = _changed_files(user, token)
    cutoff = datetime.now(timezone.utc) - timedelta(days=BASELINE_DAYS)
    with db() as conn:
        known = dict(conn.execute(
            "SELECT id, summary FROM files WHERE user_name = %s", (user,)
        ).fetchall())
        for item in files:
            if "deleted" in item:  # removed from OneDrive: drop its row
                conn.execute("DELETE FROM files WHERE id = %s AND user_name = %s", (item["id"], user))
                continue
            modified = item.get("lastModifiedDateTime")
            recent = modified is None or datetime.fromisoformat(modified) >= cutoff
            prior = known.get(item["id"])
            retry = prior is None or prior.startswith("Not read")  # unread files get another attempt
            if item["id"] in known and (not retry or not recent):
                continue  # already analysed, or an old baseline file
            if item["id"] not in known and first_run and not recent:
                conn.execute(
                    "INSERT INTO files (id, user_name, source, type, summary) VALUES (%s, %s, %s, NULL, NULL) "
                    "ON CONFLICT (id) DO NOTHING",
                    (item["id"], user, item.get("webUrl")),
                )
                continue
            kind, summary = _analyse(item, token)
            conn.execute(
                "INSERT INTO files (id, user_name, source, type, summary) VALUES (%s, %s, %s, %s, %s) "
                "ON CONFLICT (id) DO UPDATE SET source = EXCLUDED.source, "
                "type = EXCLUDED.type, summary = EXCLUDED.summary",
                (item["id"], user, item.get("webUrl"), kind, summary),
            )


def _loop():
    while True:
        for user in list(APPS):
            token = user_token(user)
            if not token:
                continue
            try:
                with SYNC_LOCK:
                    sync_files(user, token)
            except Exception:
                logging.exception("OneDrive sync failed for %s", user)
        time.sleep(INTERVAL)


def start_scheduler():
    threading.Thread(target=_loop, daemon=True).start()


def _name(source):
    return unquote(urlparse(source or "").path.rsplit("/", 1)[-1]) or "(unnamed)"


@bp.route("/files")
def files_list():
    user = session.get("user")
    with db() as conn:
        rows = conn.execute(
            "SELECT id, source, type, summary FROM files WHERE user_name = %s ORDER BY source", (user,)
        ).fetchall()
    if not rows:
        body = '<p class="muted">No files loaded yet.</p>'
    else:
        body = "".join(
            '<div class="card file">'
            f'<a href="{esc(source)}" target="_blank">{esc(_name(source))}</a>'
            f'<span class="tag">{esc(kind or "not analysed")}</span>'
            '<div class="tip">'
            f'<p><b>id</b> {esc(fid)}</p>'
            f'<p><b>source</b> {esc(source)}</p>'
            f'<p><b>type</b> {esc(kind)}</p>'
            f'<p><b>summary</b> {esc(summary)}</p>'
            '</div></div>'
            for fid, source, kind, summary in rows
        )
    return (
        '<h2>Loaded files</h2>'
        '<p><button type="button" data-open="/files/sync">Sync now</button></p>'
        f'{body}<p><button type="button" data-close>Close</button></p>'
    )


@bp.route("/files/sync")
def files_sync():
    user = session.get("user")
    token = user_token(user) if user else None
    if not token:
        return '<p class="muted">Sign in again to sync files.</p>'
    try:
        with SYNC_LOCK:
            sync_files(user, token)
    except Exception:
        logging.exception("Manual OneDrive sync failed for %s", user)
        return '<p class="muted">Sync failed. Check the server log.</p>'
    return files_list()
