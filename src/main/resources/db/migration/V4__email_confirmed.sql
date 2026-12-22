-- A confirmed email must not be saved a second time.
ALTER TABLE emails ADD COLUMN confirmed BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE emails SET confirmed = TRUE
WHERE id IN (SELECT email_id FROM invoices) OR id IN (SELECT email_id FROM routes);
