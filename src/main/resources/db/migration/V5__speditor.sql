-- The speditor: our loads and trucks, offers from the load boards, and the deals made on them.

ALTER TABLE users ADD COLUMN manager BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE users SET manager = TRUE WHERE id = (SELECT min(id) FROM users);

CREATE TABLE loads (
    id           SERIAL        PRIMARY KEY,
    client       TEXT          NOT NULL,
    contract     BOOLEAN       NOT NULL,
    origin       TEXT          NOT NULL,
    destination  TEXT          NOT NULL,
    pickup_on    DATE,
    weight_kg    NUMERIC(12,2) CHECK (weight_kg >= 0),
    status       TEXT          NOT NULL CHECK (status IN ('open', 'assigned', 'done')),
    note         TEXT,
    target_price NUMERIC(12,2) CHECK (target_price > 0),
    updated_by   TEXT          NOT NULL,
    updated_at   TIMESTAMPTZ   NOT NULL,
    version      INTEGER       NOT NULL DEFAULT 0
);

CREATE TABLE trucks (
    id          SERIAL        PRIMARY KEY,
    plate       TEXT          NOT NULL,
    type        TEXT,
    location    TEXT          NOT NULL,
    free_from   DATE,
    capacity_kg NUMERIC(12,2) CHECK (capacity_kg >= 0),
    status      TEXT          NOT NULL CHECK (status IN ('free', 'busy', 'service')),
    note        TEXT,
    updated_by  TEXT          NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    version     INTEGER       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX trucks_plate_key ON trucks (upper(replace(plate, ' ', '')));

CREATE TABLE offers (
    id           SERIAL        PRIMARY KEY,
    board        TEXT          NOT NULL CHECK (board IN ('timocom', 'trans_eu', 'speditor_net', 'other')),
    external_id  TEXT          NOT NULL,
    kind         TEXT          NOT NULL CHECK (kind IN ('load', 'truck')),
    company      TEXT          NOT NULL,
    origin       TEXT          NOT NULL,
    destination  TEXT,
    available_on DATE,
    weight_kg    NUMERIC(12,2) CHECK (weight_kg >= 0),
    price        NUMERIC(12,2) CHECK (price > 0),
    contact_name TEXT,
    phone        TEXT,
    email        TEXT,
    dismissed    BOOLEAN       NOT NULL DEFAULT FALSE,
    UNIQUE (board, external_id)
);

CREATE TABLE deals (
    id           SERIAL        PRIMARY KEY,
    offer_id     INTEGER       NOT NULL REFERENCES offers(id),
    load_id      INTEGER       REFERENCES loads(id),
    truck_id     INTEGER       REFERENCES trucks(id),
    user_id      INTEGER       NOT NULL REFERENCES users(id),
    target_price NUMERIC(12,2) CHECK (target_price > 0),
    agreed_price NUMERIC(12,2) CHECK (agreed_price > 0),
    approved     BOOLEAN       NOT NULL DEFAULT FALSE,
    status       TEXT          NOT NULL CHECK (status IN ('open', 'price_check', 'agreed', 'dropped')),
    subject      TEXT          NOT NULL,
    draft        TEXT          NOT NULL,
    sent_text    TEXT,
    sent_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ   NOT NULL,
    version      INTEGER       NOT NULL DEFAULT 0,
    CHECK (load_id IS NOT NULL OR truck_id IS NOT NULL)
);

CREATE UNIQUE INDEX deals_offer_active ON deals (offer_id) WHERE status <> 'dropped';
CREATE INDEX deals_load_id_idx ON deals (load_id);
CREATE INDEX deals_truck_id_idx ON deals (truck_id);
CREATE INDEX deals_user_id_idx ON deals (user_id);
