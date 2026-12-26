ALTER TABLE users ADD COLUMN role TEXT NOT NULL DEFAULT 'employee'
    CHECK (role IN ('employee', 'client_admin', 'app_manager'));
UPDATE users SET role = 'client_admin' WHERE manager;
UPDATE users SET role = 'app_manager' WHERE id = (SELECT min(id) FROM users WHERE manager);
-- The column manager stays, unused: a deploy that goes back to the previous version needs it.
