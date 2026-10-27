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


def ask(prompt):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=1024,
        messages=[{"role": "user", "content": prompt}],
    )
    return reply.content[0].text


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
