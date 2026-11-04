import logging
import threading
from datetime import datetime

import requests

from ai import classify_mail, extract_invoice, extract_load, rank_emails
from config import GRAPH
from database import db, known_companies, our_company

INBOX_SIZE = 10
EXTRACTIONS = {}  # mail id -> {"subject", "kind", ...extracted fields} (memory only)
MAILS = {}  # user -> latest inbox list shown on the page (memory only)


def _graph(token, path):
    headers = {"Authorization": f"Bearer {token}", "Prefer": 'outlook.body-content-type="text"'}
    return requests.get(f"{GRAPH}{path}", headers=headers).json().get("value", [])


def _unanswered(token, inbox):
    """Inbox emails with no later reply from the user in their conversation."""
    latest_reply = {}
    for s in _graph(token, "/me/mailFolders/sentitems/messages?$top=100&$select=conversationId,sentDateTime"):
        sent_at = datetime.fromisoformat(s["sentDateTime"])
        conv = s["conversationId"]
        latest_reply[conv] = max(sent_at, latest_reply.get(conv, sent_at))
    return [
        m for m in inbox
        if not (m["conversationId"] in latest_reply
                and latest_reply[m["conversationId"]] >= datetime.fromisoformat(m["receivedDateTime"]))
    ]


def _update_todos(user, unanswered, new_ids):
    current = {m["id"] for m in unanswered}
    with db() as conn:
        rows = dict(conn.execute(
            "SELECT message_id, status FROM todos WHERE user_name = %s", (user,)
        ).fetchall())
        for mid, status in rows.items():
            if status == "open" and mid not in current:  # user replied since last run
                conn.execute(
                    "UPDATE todos SET status = 'answered' WHERE user_name = %s AND message_id = %s",
                    (user, mid),
                )
        if not (new_ids & current):  # no new related unanswered mail: no Claude call
            return
        batch = [
            m for m in unanswered
            if (rows.get(m["id"]) == "open") or (m["id"] in new_ids and m["id"] not in rows)
        ]
        ranked = {r["n"]: r for r in rank_emails(
            [{"subject": m["subject"], "body": m["body"]["content"]} for m in batch]
        )}
        for n, m in enumerate(batch, start=1):
            r = ranked.get(n, {})
            conn.execute(
                "INSERT INTO todos (user_name, message_id, subject, reason, rank) "
                "VALUES (%s, %s, %s, %s, %s) "
                "ON CONFLICT (user_name, message_id) DO UPDATE "
                "SET rank = EXCLUDED.rank, reason = EXCLUDED.reason",
                (user, m["id"], m["subject"], r.get("reason"), r.get("rank")),
            )


def process(user, token):
    """Extract new inbox emails, then update the user's todos. Runs at sign-in and when new mail is detected."""
    inbox = _graph(
        token,
        f"/me/mailFolders/inbox/messages?$top={INBOX_SIZE}"
        "&$select=id,subject,conversationId,receivedDateTime,body",
    )
    companies = known_companies()
    ours = our_company()
    new = [m for m in inbox if m["id"] not in EXTRACTIONS]
    for m in new:
        subject = m.get("subject") or "(no subject)"
        body = m["body"]["content"]
        kind = classify_mail(subject, body, companies, ours)
        ext = {"subject": subject, "kind": kind}
        if kind == "invoice":
            ext.update(extract_invoice(subject, body, companies, ours))
        elif kind == "load":
            ext.update(extract_load(subject, body, companies, ours))
        EXTRACTIONS[m["id"]] = ext

    related = [m for m in inbox if EXTRACTIONS[m["id"]]["kind"] != "unrelated"]
    _update_todos(user, _unanswered(token, related), {m["id"] for m in new})
    MAILS[user] = [
        {"id": m["id"], "subject": EXTRACTIONS[m["id"]]["subject"], "preview": m["body"]["content"][:200],
         "kind": EXTRACTIONS[m["id"]]["kind"]}
        for m in inbox
    ]


def get_message(token, mail_id):
    headers = {"Authorization": f"Bearer {token}", "Prefer": 'outlook.body-content-type="text"'}
    return requests.get(f"{GRAPH}/me/messages/{mail_id}?$select=subject,body", headers=headers).json()


SYNCING = set()  # users whose sync is running in the background (memory only)


def start_sync(user, token):
    """Run process() in a background thread so the page doesn't wait on Claude."""
    if user in SYNCING:
        return
    SYNCING.add(user)

    def run():
        try:
            process(user, token)
        except Exception:
            logging.exception("sync failed for %s", user)
        finally:
            SYNCING.discard(user)

    threading.Thread(target=run, daemon=True).start()
