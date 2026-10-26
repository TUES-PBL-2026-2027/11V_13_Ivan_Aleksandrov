CREATE TABLE companies (
    id   SERIAL PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE invoices (
    id         SERIAL PRIMARY KEY,
    company_id INTEGER REFERENCES companies(id),
    amount     NUMERIC(12, 2)
);
