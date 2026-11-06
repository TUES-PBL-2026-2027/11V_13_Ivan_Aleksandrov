CREATE TABLE IF NOT EXISTS companies (
    id   SERIAL PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS invoices (
    id         SERIAL PRIMARY KEY,
    company_id INTEGER REFERENCES companies(id),
    amount     NUMERIC(12, 2)
);

CREATE TABLE IF NOT EXISTS routes (
    id          SERIAL PRIMARY KEY,
    company_id  INTEGER REFERENCES companies(id),
    destination TEXT,
    origin      TEXT,
    "load"      NUMERIC(12, 2)  -- kg
);

CREATE TABLE IF NOT EXISTS settings (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS todos (
    id         SERIAL PRIMARY KEY,
    user_name  TEXT NOT NULL,
    message_id TEXT NOT NULL,
    subject    TEXT,
    reason     TEXT,
    rank       INTEGER,
    status     TEXT NOT NULL DEFAULT 'open',
    UNIQUE (user_name, message_id)
);

CREATE TABLE IF NOT EXISTS pending_confirmations (
    id         SERIAL PRIMARY KEY,
    user_name  TEXT NOT NULL,
    message_id TEXT NOT NULL,
    subject    TEXT,
    kind       TEXT NOT NULL,
    data       JSONB NOT NULL,
    UNIQUE (user_name, message_id)
);

CREATE TABLE IF NOT EXISTS files (
    id        TEXT PRIMARY KEY,
    user_name TEXT NOT NULL,
    source    TEXT,
    type      TEXT,
    summary   TEXT
);

CREATE TABLE IF NOT EXISTS emails (
    id           TEXT PRIMARY KEY,
    user_name    TEXT NOT NULL,
    content_hash TEXT NOT NULL,
    data         JSONB NOT NULL
);

CREATE TABLE IF NOT EXISTS subscriptions (
    id         TEXT PRIMARY KEY,
    user_name  TEXT NOT NULL,
    resource   TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
