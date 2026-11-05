import base64
import anthropic

MODEL = "claude-haiku-5-5"

CLASSIFY_TOOL = {
    "name": "classify_mail",
    "description": "Classify the email as an invoice, a freight load, or unrelated.",
    "input_schema": {
        "type": "object",
        "properties": {
            "kind": {"type": "string", "enum": ["invoice", "load", "unrelated"]},
        },
        "required": ["kind"],
    },
}

EXTRACT_TOOL = {
    "name": "record_invoice",
    "description": "Record the company and amount of the invoice in the email. Use null if unsure.",
    "input_schema": {
        "type": "object",
        "properties": {
            "company": {"type": ["string", "null"]},
            "amount": {"type": ["number", "null"]},
        },
        "required": ["company", "amount"],
    },
}

LOAD_TOOL = {
    "name": "record_load",
    "description": "Record the company, origin, destination and weight in kg of the freight load in the email. Use null if unsure.",
    "input_schema": {
        "type": "object",
        "properties": {
            "company": {"type": ["string", "null"]},
            "origin": {"type": ["string", "null"]},
            "destination": {"type": ["string", "null"]},
            "load": {"type": ["number", "null"]},
        },
        "required": ["company", "origin", "destination", "load"],
    },
}


RANK_TOOL = {
    "name": "rank_emails",
    "description": "Rank unanswered emails according to provided instructions.",
    "input_schema": {
        "type": "object",
        "properties": {
            "ranking": {
                "type": "array",
                "items": {
                    "type": "object",
                    "properties": {
                        "n": {"type": "integer"},
                        "rank": {"type": "integer"},
                        "reason": {"type": "string"},
                    },
                    "required": ["n", "rank", "reason"],
                },
            },
        },
        "required": ["ranking"],
    },
}


def rank_emails(items):
    """items: list of {"subject", "body"}. Returns [{"n", "rank", "reason"}], n is 1-based."""
    text = "\n\n".join(
        f"[{n}] Subject: {m['subject']}\n{m['body'][:1500]}" for n, m in enumerate(items, start=1)
    )
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=2048,
        tools=[RANK_TOOL],
        tool_choice={"type": "tool", "name": "rank_emails"},
        messages=[{
            "role": "user",
            "content": "Rank unanswered emails against each other by how urgently the forwarder should reply, unless the email is irrelevant to transport,logistics,business,expenses. Rank 1 is most urgent.Compare them against each other. Give a one-line reason each.\n\n"
                       + text,
        }],
    )
    return next(b.input for b in reply.content if b.type == "tool_use")["ranking"]


def ask(prompt):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=2048,
        messages=[{"role": "user", "content": prompt}],
    )
    return "".join(b.text for b in reply.content if b.type == "text")


def _run_tool(tool, subject, body, companies, ours):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=512,
        tools=[tool],
        tool_choice={"type": "tool", "name": tool["name"]},
        messages=[{
            "role": "user",
            "content": f"Our company: {ours or 'unknown'}. The company in the email is the other party, never us.\n"
                       f"Known companies: {', '.join(companies)}\n"
                       f"If the email is from a known company, use its exact name.\n\n"
                       f"Subject: {subject}\n\n{body}",
        }],
    )
    return next(b.input for b in reply.content if b.type == "tool_use")


def classify_mail(subject, body, companies, ours):
    return _run_tool(CLASSIFY_TOOL, subject, body, companies, ours)["kind"]


def extract_invoice(subject, body, companies, ours):
    return _run_tool(EXTRACT_TOOL, subject, body, companies, ours)


def extract_load(subject, body, companies, ours):
    return _run_tool(LOAD_TOOL, subject, body, companies, ours)


def draft_reply(subject, body, ours):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=2048,
        messages=[{
            "role": "user",
            "content": f"Write a short, polite reply to this email on behalf of {ours or 'our company'}. "
                       f"Plain text, no subject line, sign off with the company name.\n\n"
                       f"Subject: {subject}\n\n{body[:3000]}",
        }],
    )
    return "".join(b.text for b in reply.content if b.type == "text")


FILE_TOOL = {
    "name": "record_file",
    "description": "Classify the OneDrive file (invoice, load, contract, report, other) and summarise it in 1-2 sentences.",
    "input_schema": {
        "type": "object",
        "properties": {
            "type": {"type": "string"},
            "summary": {"type": "string"},
        },
        "required": ["type", "summary"],
    },
}


def analyze_file(name, data):
    """data: raw bytes for PDF/text files, or None to analyse from the file name only."""
    content = []
    if data and name.lower().endswith(".pdf"):
        content.append({"type": "document", "source": {
            "type": "base64", "media_type": "application/pdf",
            "data": base64.b64encode(data).decode(),
        }})
    elif data:
        content.append({"type": "text", "text": data.decode("utf-8", "replace")[:20000]})
    content.append({"type": "text", "text": f"File name: {name}"})
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=512,
        tools=[FILE_TOOL],
        tool_choice={"type": "tool", "name": "record_file"},
        messages=[{"role": "user", "content": content}],
    )
    return next(b.input for b in reply.content if b.type == "tool_use")


MATCH_TOOL = {
    "name": "match_reply",
    "description": "Return the number of the sent email that answers the received email, or null if none does.",
    "input_schema": {
        "type": "object",
        "properties": {"index": {"type": ["integer", "null"]}},
        "required": ["index"],
    },
}


def find_reply(subject, body, sent):
    """sent: list of (subject, body). Returns the 1-based index of the matching sent email, or None."""
    options = "\n\n".join(f"[{i}] Subject: {s}\n{b[:300]}" for i, (s, b) in enumerate(sent, 1))
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=64,
        tools=[MATCH_TOOL],
        tool_choice={"type": "tool", "name": "match_reply"},
        messages=[{
            "role": "user",
            "content": f"Received email:\nSubject: {subject}\n{body[:1000]}\n\n"
                       f"Which of our sent emails below handles this same request? Answer null if none does.\n\n{options}",
        }],
    )
    return next(b.input for b in reply.content if b.type == "tool_use")["index"]
