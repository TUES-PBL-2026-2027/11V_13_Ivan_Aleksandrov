-- Dismissed todos are kept, so the next sync does not add them again.
ALTER TABLE todos DROP CONSTRAINT todos_status_check;
ALTER TABLE todos ADD CONSTRAINT todos_status_check CHECK (status IN ('open', 'done', 'dismissed'));
