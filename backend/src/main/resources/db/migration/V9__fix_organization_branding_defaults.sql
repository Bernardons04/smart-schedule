-- V9__fix_organization_branding_defaults.sql
-- Aligns theme_mode and primary_color contract across DB, backend and frontend.
--
-- Contract:
--   theme_mode   : 'light' | 'dark'  (lowercase only)
--   primary_color: valid hex #RRGGBB
--   Default theme : 'dark'
--   Default color : '#0F5257'
--
-- This migration:
--   1. Drops the old uppercase check constraint first.
--   2. Normalizes existing rows that carry V8 defaults ('SYSTEM', '#0ea5e9').
--   3. Adds the new check constraint to enforce lowercase 'light'/'dark' only.
--   4. Updates the column defaults so new rows inherit the correct values.

-- 1. Drop old constraint first so that updates to lowercase 'dark' / 'light' succeed
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_organizations_theme_mode'
    ) THEN
        ALTER TABLE organizations DROP CONSTRAINT chk_organizations_theme_mode;
    END IF;
END $$;

-- 2. Normalize theme_mode: 'SYSTEM', 'LIGHT', 'DARK' → 'dark' or 'light'
UPDATE organizations
SET theme_mode = CASE
    WHEN LOWER(theme_mode) IN ('light', 'dark') THEN LOWER(theme_mode)
    ELSE 'dark'
END
WHERE theme_mode NOT IN ('light', 'dark');

-- 3. Normalize primary_color: '#0ea5e9' (incorrect V8 default) → '#0F5257'
UPDATE organizations
SET primary_color = '#0F5257'
WHERE primary_color = '#0ea5e9';

-- 4. Add new check constraint for lowercase 'light' and 'dark'
ALTER TABLE organizations
    ADD CONSTRAINT chk_organizations_theme_mode
    CHECK (theme_mode IN ('light', 'dark'));

-- 5. Fix column defaults
ALTER TABLE organizations
    ALTER COLUMN theme_mode    SET DEFAULT 'dark',
    ALTER COLUMN primary_color SET DEFAULT '#0F5257';
