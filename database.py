import os

import psycopg


def db():
    return psycopg.connect(os.environ["DATABASE_URL"])


def known_companies():
    with db() as conn:
        return [name for (name,) in conn.execute("SELECT name FROM companies ORDER BY name")]


def our_company():
    with db() as conn:
        row = conn.execute("SELECT value FROM settings WHERE key = 'our_company'").fetchone()
    return row[0] if row else None


def set_our_company(name):
    with db() as conn:
        conn.execute(
            "INSERT INTO settings (key, value) VALUES ('our_company', %s) "
            "ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value",
            (name,),
        )


def get_setting(key):
    with db() as conn:
        row = conn.execute("SELECT value FROM settings WHERE key = %s", (key,)).fetchone()
    return row[0] if row else None


def set_setting(key, value):
    with db() as conn:
        conn.execute(
            "INSERT INTO settings (key, value) VALUES (%s, %s) "
            "ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value",
            (key, value),
        )
