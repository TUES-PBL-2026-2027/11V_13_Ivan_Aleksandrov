import os

import psycopg


def db():
    return psycopg.connect(os.environ["DATABASE_URL"])


def known_companies():
    with db() as conn:
        return [name for (name,) in conn.execute("SELECT name FROM companies ORDER BY name")]
