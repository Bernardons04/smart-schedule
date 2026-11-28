-- V8__add_organization_branding.sql
-- Adds primary_color and theme_mode to organizations table
-- Provisions the organization-assets bucket in Supabase Storage with public read policy

-- 1. Check prerequisite role smartschedule_app
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app não está provisionada. Provisione-a manualmente antes de executar esta migration.';
    END IF;
END $$;

-- 2. Add branding columns to organizations table
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS primary_color VARCHAR(7) NOT NULL DEFAULT '#0ea5e9',
    ADD COLUMN IF NOT EXISTS theme_mode VARCHAR(10) NOT NULL DEFAULT 'SYSTEM';

-- 3. Add constraints for branding columns if they do not exist
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_organizations_primary_color'
    ) THEN
        ALTER TABLE organizations
            ADD CONSTRAINT chk_organizations_primary_color
            CHECK (primary_color ~* '^#[0-9a-f]{6}$');
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_organizations_theme_mode'
    ) THEN
        ALTER TABLE organizations
            ADD CONSTRAINT chk_organizations_theme_mode
            CHECK (theme_mode IN ('LIGHT', 'DARK', 'SYSTEM'));
    END IF;
END $$;

-- 4. Provision the organization-assets bucket in Supabase Storage
--    public = true → CDN serves objects at /storage/v1/object/public/... URL.
--    file_size_limit = 2097152 (2 MB).
--    allowed_mime_types restricts uploads to JPEG, PNG, and WebP.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types, created_at, updated_at)
VALUES (
    'organization-assets',
    'organization-assets',
    true,
    2097152,
    ARRAY['image/jpeg', 'image/png', 'image/webp'],
    NOW(),
    NOW()
)
ON CONFLICT (id) DO UPDATE
    SET public             = true,
        file_size_limit    = 2097152,
        allowed_mime_types = ARRAY['image/jpeg', 'image/png', 'image/webp'],
        updated_at         = NOW();

-- 5. Allow public (unauthenticated) reads on all objects in organization-assets bucket
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM   pg_policies
        WHERE  schemaname = 'storage'
          AND  tablename  = 'objects'
          AND  policyname = 'organization_assets_public_read'
    ) THEN
        CREATE POLICY organization_assets_public_read
            ON storage.objects
            FOR SELECT
            USING (bucket_id = 'organization-assets');
    END IF;
END $$;
