-- V7__provision_storage_service_images.sql
-- Provisions the service-images bucket in Supabase Storage.
--
-- Prerequisites:
--   - Supabase project must be reachable from the migration runner.
--   - Flyway user must have INSERT privileges on storage.buckets and
--     CREATE POLICY privileges on storage.objects (the postgres superuser satisfies both).
--
-- This migration is IDEMPOTENT: it can be re-applied safely.

-- 1. Create the bucket if it does not already exist.
--    public = true  → CDN serves objects at the /storage/v1/object/public/... URL.
--    file_size_limit = 2097152 (2 MB) is enforced by the Storage API before the object reaches the DB.
--    allowed_mime_types restricts uploads to JPEG, PNG, and WebP at the API level.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types, created_at, updated_at)
VALUES (
    'service-images',
    'service-images',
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

-- 2. Allow public (unauthenticated) reads on all objects in this bucket.
--    INSERT / UPDATE / DELETE remain restricted to the service_role JWT (bypassrls = true),
--    so no write policies are required for anon or authenticated roles.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM   pg_policies
        WHERE  schemaname = 'storage'
          AND  tablename  = 'objects'
          AND  policyname = 'service_images_public_read'
    ) THEN
        CREATE POLICY service_images_public_read
            ON storage.objects
            FOR SELECT
            USING (bucket_id = 'service-images');
    END IF;
END $$;

