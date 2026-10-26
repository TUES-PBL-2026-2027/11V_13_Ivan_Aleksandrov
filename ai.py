import anthropic

MODEL = "claude-haiku-5-5"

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


def ask(prompt):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=1024,
        messages=[{"role": "user", "content": prompt}],
    )
    return reply.content[0].text


def extract_invoice(subject, body, companies):
    reply = anthropic.Anthropic().messages.create(
        model=MODEL,
        max_tokens=512,
        tools=[EXTRACT_TOOL],
        tool_choice={"type": "tool", "name": "record_invoice"},
        messages=[{
            "role": "user",
            "content": f"Known companies: {', '.join(companies)}\n"
                       f"If the invoice is from a known company, use its exact name.\n\n"
                       f"Subject: {subject}\n\n{body}",
        }],
    )
    return next(b.input for b in reply.content if b.type == "tool_use")
