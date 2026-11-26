-- Migration V1: Enable PostgreSQL extensions
-- Note: btree_gist is required for GiST exclusion constraints with scalar types (= on UUID and && on tstzrange)
CREATE EXTENSION IF NOT EXISTS btree_gist;
