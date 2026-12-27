-- The offer agents: the body type of an offer, and what the agents think of each offer for each of our trucks or loads.

ALTER TABLE offers ADD COLUMN body_type TEXT
    CHECK (body_type IN ('tilt', 'box', 'refrigerated', 'flatbed', 'tanker', 'other'));

CREATE TABLE finds (
    id             SERIAL        PRIMARY KEY,
    offer_id       INTEGER       NOT NULL REFERENCES offers(id),
    truck_id       INTEGER       REFERENCES trucks(id),
    load_id        INTEGER       REFERENCES loads(id),
    seen           INTEGER       NOT NULL,
    interesting    BOOLEAN       NOT NULL,
    reason         TEXT          NOT NULL,
    price          NUMERIC(12,2) CHECK (price > 0),
    price_low      NUMERIC(12,2) CHECK (price_low > 0),
    price_high     NUMERIC(12,2) CHECK (price_high > 0),
    similar_offers INTEGER,
    price_note     TEXT,
    priced_on      DATE,
    CHECK ((truck_id IS NULL) <> (load_id IS NULL)),
    UNIQUE (offer_id, truck_id),
    UNIQUE (offer_id, load_id)
);
