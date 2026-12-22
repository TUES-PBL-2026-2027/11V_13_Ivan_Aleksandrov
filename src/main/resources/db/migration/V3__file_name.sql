-- The name cannot be read from source: links to Office documents all end in "Doc.aspx".
ALTER TABLE files ADD COLUMN name TEXT NOT NULL;
