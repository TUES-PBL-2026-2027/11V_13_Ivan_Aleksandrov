-- Target schema from docs/intermond-database.pdf, plus the columns and tables listed in java-rewrite-plan.txt (D4).

CREATE TABLE users (
    id           SERIAL      PRIMARY KEY,
    entra_oid    TEXT        NOT NULL UNIQUE,
    display_name TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sync_state (
    user_id        INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    onedrive_delta TEXT,
    needs_sync     BOOLEAN NOT NULL DEFAULT false
);

CREATE TABLE subscriptions (
    id         TEXT        PRIMARY KEY,
    user_id    INTEGER     NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resource   TEXT        NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, resource)
);

CREATE TABLE files (
    id      TEXT    PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source  TEXT,
    type    TEXT,
    summary TEXT
);

CREATE TABLE emails (
    id           TEXT        PRIMARY KEY,
    user_id      INTEGER     NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject      TEXT        NOT NULL,
    kind         TEXT        NOT NULL CHECK (kind IN ('invoice', 'load', 'unrelated')),
    content_hash TEXT        NOT NULL,
    data         JSONB       NOT NULL DEFAULT '{}',
    received_at  TIMESTAMPTZ NOT NULL,
    preview      TEXT        NOT NULL DEFAULT ''
);

CREATE TABLE todos (
    id       SERIAL  PRIMARY KEY,
    email_id TEXT    NOT NULL UNIQUE REFERENCES emails(id) ON DELETE CASCADE,
    reason   TEXT,
    rank     INTEGER CHECK (rank > 0),
    status   TEXT    NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'done'))
);

-- Sent emails already compared with a todo, so the model is not asked about them twice.
CREATE TABLE todo_checked_sent (
    todo_id INTEGER NOT NULL REFERENCES todos(id) ON DELETE CASCADE,
    sent_id TEXT    NOT NULL,
    PRIMARY KEY (todo_id, sent_id)
);

CREATE TABLE pending_confirmations (
    email_id TEXT  PRIMARY KEY REFERENCES emails(id) ON DELETE CASCADE,
    data     JSONB NOT NULL
);

CREATE TABLE companies (
    id   SERIAL PRIMARY KEY,
    name TEXT   NOT NULL
);

CREATE TABLE invoices (
    id         SERIAL        PRIMARY KEY,
    company_id INTEGER       NOT NULL REFERENCES companies(id),
    email_id   TEXT          REFERENCES emails(id) ON DELETE SET NULL,
    amount     NUMERIC(12,2) CHECK (amount >= 0)
);

CREATE TABLE routes (
    id          SERIAL        PRIMARY KEY,
    company_id  INTEGER       NOT NULL REFERENCES companies(id),
    email_id    TEXT          REFERENCES emails(id) ON DELETE SET NULL,
    origin      TEXT,
    destination TEXT,
    load_kg     NUMERIC(12,2) CHECK (load_kg >= 0)
);

CREATE TABLE settings (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

-- Spring Security's token store (oauth2-client-schema-postgres.sql), keyed by the user's Entra oid.
CREATE TABLE oauth2_authorized_client (
    client_registration_id  VARCHAR(100)  NOT NULL,
    principal_name          VARCHAR(200)  NOT NULL,
    access_token_type       VARCHAR(100)  NOT NULL,
    access_token_value      BYTEA         NOT NULL,
    access_token_issued_at  TIMESTAMP     NOT NULL,
    access_token_expires_at TIMESTAMP     NOT NULL,
    access_token_scopes     VARCHAR(1000) DEFAULT NULL,
    refresh_token_value     BYTEA         DEFAULT NULL,
    refresh_token_issued_at TIMESTAMP     DEFAULT NULL,
    created_at              TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (client_registration_id, principal_name)
);

CREATE UNIQUE INDEX companies_name_ci ON companies (lower(name));
CREATE INDEX ON emails (user_id);
CREATE INDEX ON files (user_id);
CREATE INDEX ON invoices (company_id);
CREATE INDEX ON invoices (email_id);
CREATE INDEX ON routes (company_id);
CREATE INDEX ON routes (email_id);
