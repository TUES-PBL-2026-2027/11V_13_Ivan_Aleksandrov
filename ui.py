import html


def page(body):
    return (
        "<!doctype html><html><head><meta charset='utf-8'><title>FreightBrain</title>"
        "<link rel='stylesheet' href='/static/style.css'></head>"
        f"<body>{body}<script src='/static/app.js'></script></body></html>"
    )


def esc(value):
    return html.escape(str(value), quote=True)
