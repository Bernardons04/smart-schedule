-- V6__create_seed_metadata_table.sql
-- Phase 8: Demo Seed provenance and execution control

-- 1. Check prerequisite role smartschedule_app
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app does not exist. Please provision it administratively before running migrations.';
    END IF;
END $$;

-- 2. Create seed_metadata table
CREATE TABLE seed_metadata (
    entity_type VARCHAR(50) NOT NULL,
    entity_id   UUID NOT NULL,
    seed_tag    VARCHAR(50) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_type, entity_id)
);

CREATE INDEX idx_seed_metadata_tag ON seed_metadata(seed_tag);

-- 3. Enable Row Level Security (RLS)
ALTER TABLE seed_metadata ENABLE ROW LEVEL SECURITY;

-- 4. Grant DML permissions and explicit policy for application role
GRANT SELECT, INSERT, UPDATE, DELETE ON seed_metadata TO smartschedule_app;

CREATE POLICY seed_metadata_smartschedule_app_policy
    ON seed_metadata
    FOR ALL
    TO smartschedule_app
    USING (true)
    WITH CHECK (true);
