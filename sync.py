import hashlib
import logging
import threading
from datetime import datetime

import requests

from ai import classify_mail, extract_invoice, extract_load, find_reply, rank_emails
from config import GRAPH
from database import db, known_companies, our_company
from psycopg.types.json import Jsonb

INBOX_SIZE = 10
EXTRACTIONS = {}  # mail id -> {"subject", "kind", ...extracted fields} (mirror of the emails table)
MAILS = {}  # user -> latest inbox list shown on the page (memory only)


def _graph(token, path):
    headers = {"Authorization": f"Bearer {token}", "Prefer": 'outlook.body-content-type="text"'}
    return requests.get(f"{GRAPH}{path}", headers=headers).json().get("value", [])


def _with_replies(body, replies):
    """Append our replies to the email text, so they are analysed and hashed with it."""
    return body + "".join(
        f"\n\n--- Our reply sent {r['sentDateTime']} ---\n{r['body']['content'][:2000]}" for r in replies
    )


def get_replies(token, conv):
    """Our replies in one conversation, oldest first, for showing in the mail view."""
    if not conv:
        return []
    headers = {"Authorization": f"Bearer {token}", "Prefer": 'outlook.body-content-type="text"'}
    res = requests.get(
        f"{GRAPH}/me/mailFolders/sentitems/messages",
        params={"$filter": f"conversationId eq '{conv}'", "$select": "subject,body,sentDateTime"},
        headers=headers,
    )
    if res.status_code != 200:
        logging.warning("Reply lookup failed: %s %s", res.status_code, res.text[:300])
        return []
    return sorted(res.json().get("value", []), key=lambda r: r["sentDateTime"])


def _unanswered(sent, inbox):
    """Inbox emails with no later reply from the user in their conversation."""
    latest_reply = {}
    for s in sent:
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
                    "DELETE FROM todos WHERE user_name = %s AND message_id = %s",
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


CHECKED = {}  # (user, todo id) -> sent ids already checked for that todo (memory only)


def _norm(subject):
    s = (subject or "").strip().lower()
    prefixes = ("re:", "fw:", "fwd:")
    while s.startswith(prefixes):
        s = s.split(":", 1)[1].strip()
    return s


def _close_answered_by_sent(user, token, sent):
    """Delete open todos whose subject matches one of our sent emails that the model confirms answers them."""
    with db() as conn:
        open_todos = conn.execute(
            "SELECT id, message_id, subject FROM todos WHERE user_name = %s AND status = 'open'", (user,)
        ).fetchall()
        for tid, mid, subject in open_todos:
            checked = CHECKED.setdefault((user, tid), set())
            related = [
                s for s in sent
                if _norm(s.get("subject")) == _norm(subject) and s["id"] not in checked
            ]
            if not related:  # no new sent email on this subject: no API call
                continue
            checked.update(s["id"] for s in related)
            original = get_message(token, mid)
            index = find_reply(
                subject,
                original["body"]["content"],
                [(s.get("subject") or "", s["body"]["content"]) for s in related],
            )
            if index:
                conn.execute("DELETE FROM todos WHERE id = %s", (tid,))


def process(user, token):
    """Extract new inbox emails, then update the user's todos. Runs at sign-in and when new mail is detected."""
    inbox = _graph(
        token,
        f"/me/mailFolders/inbox/messages?$top={INBOX_SIZE}"
        "&$select=id,subject,conversationId,receivedDateTime,body",
    )
    companies = known_companies()
    ours = our_company()
    sent = _graph(token, "/me/mailFolders/sentitems/messages?$top=100&$select=id,subject,conversationId,sentDateTime,body")
    replies = {}
    for s in sorted(sent, key=lambda s: s["sentDateTime"]):
        replies.setdefault(s["conversationId"], []).append(s)
    new = []  # ids analysed this run: new mail, or mail whose subject/body/replies changed
    with db() as conn:
        for m in inbox:
            subject = m.get("subject") or "(no subject)"
            body = _with_replies(m["body"]["content"], replies.get(m["conversationId"], []))
            digest = hashlib.sha256(f"{subject}\n{body}".encode()).hexdigest()
            row = conn.execute(
                "SELECT content_hash, data FROM emails WHERE id = %s", (m["id"],)
            ).fetchone()
            if row and row[0] == digest:  # unchanged: reuse the stored classification, no Claude call
                EXTRACTIONS[m["id"]] = row[1]
                continue
            kind = classify_mail(subject, body, companies, ours)
            ext = {"subject": subject, "kind": kind}
            if kind == "invoice":
                ext.update(extract_invoice(subject, body, companies, ours))
            elif kind == "load":
                ext.update(extract_load(subject, body, companies, ours))
            conn.execute(
                "INSERT INTO emails (id, user_name, content_hash, data) VALUES (%s, %s, %s, %s) "
                "ON CONFLICT (id) DO UPDATE SET content_hash = EXCLUDED.content_hash, data = EXCLUDED.data",
                (m["id"], user, digest, Jsonb(ext)),
            )
            EXTRACTIONS[m["id"]] = ext
            new.append(m["id"])

    related = [m for m in inbox if EXTRACTIONS[m["id"]]["kind"] != "unrelated"]
    _update_todos(user, _unanswered(sent, related), set(new))
    _close_answered_by_sent(user, token, sent)
    MAILS[user] = [
        {"id": m["id"], "subject": EXTRACTIONS[m["id"]]["subject"], "preview": m["body"]["content"][:200],
         "kind": EXTRACTIONS[m["id"]]["kind"]}
        for m in inbox
    ]


def get_message(token, mail_id):
    headers = {"Authorization": f"Bearer {token}", "Prefer": 'outlook.body-content-type="text"'}
    return requests.get(f"{GRAPH}/me/messages/{mail_id}?$select=subject,body,conversationId,receivedDateTime", headers=headers).json()


SYNCING = set()  # users whose sync is running in the background (memory only)


SYNC_STATE = threading.Lock()  # guards SYNCING and RERUN
RERUN = set()  # users who got a trigger while a sync was running


def start_sync(user, token):
    """Run process() in a background thread so the page doesn't wait on Claude."""
    with SYNC_STATE:
        if user in SYNCING:
            RERUN.add(user)  # changes arrived mid-run: run once more when it finishes
            return
        SYNCING.add(user)

    def run():
        while True:
            try:
                process(user, token)
            except Exception:
                logging.exception("sync failed for %s", user)
            with SYNC_STATE:
                if user not in RERUN:
                    SYNCING.discard(user)
                    return
                RERUN.discard(user)

    threading.Thread(target=run, daemon=True).start()
