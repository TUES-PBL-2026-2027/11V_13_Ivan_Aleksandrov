CREATE TABLE companies (
    id   SERIAL PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE invoices (
    id         SERIAL PRIMARY KEY,
    company_id INTEGER REFERENCES companies(id),
    amount     NUMERIC(12, 2)
);

CREATE TABLE routes (
    id          SERIAL PRIMARY KEY,
    company_id  INTEGER REFERENCES companies(id),
    destination TEXT,
    origin      TEXT,
    "load"      NUMERIC(12, 2)  -- kg
);

CREATE TABLE settings (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
