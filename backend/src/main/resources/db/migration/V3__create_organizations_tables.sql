-- V3__create_organizations_tables.sql
-- Phase 3: Organizations, Organization Members, and Professionals

-- 1. Check prerequisite role smartschedule_app
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app não está provisionada. Provisione-a manualmente antes de executar esta migration.';
    END IF;
END $$;

-- 2. Create organizations table
CREATE TABLE organizations (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                      VARCHAR(255) NOT NULL,
    slug                      VARCHAR(100) NOT NULL,
    logo_url                  VARCHAR(500),
    cover_url                 VARCHAR(500),
    address_text              VARCHAR(500),
    contact_phone             VARCHAR(20),
    cancellation_notice_hours INT NOT NULL DEFAULT 2,
    created_at                TIMESTAMPTZ NOT NULL,
    updated_at                TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_organizations_slug UNIQUE (slug),
    CONSTRAINT chk_organizations_slug
        CHECK (slug ~ '^[a-z0-9]([a-z0-9-]{0,98}[a-z0-9])?$'),
    CONSTRAINT chk_cancellation_hours
        CHECK (cancellation_notice_hours >= 0)
);

-- 3. Create organization_members table
CREATE TABLE organization_members (
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id         UUID NOT NULL REFERENCES users(id),
    role            VARCHAR(20) NOT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (organization_id, user_id),
    CONSTRAINT chk_members_role CHECK (role IN ('OWNER', 'COLLABORATOR'))
);

-- 4. Create professionals table
CREATE TABLE professionals (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id         UUID NOT NULL REFERENCES users(id),
    bio             TEXT,
    is_active       BOOLEAN NOT NULL DEFAULT false,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_professionals_org_user UNIQUE (organization_id, user_id),
    CONSTRAINT uq_professionals_id_org UNIQUE (id, organization_id),
    CONSTRAINT fk_professionals_membership
        FOREIGN KEY (organization_id, user_id)
        REFERENCES organization_members(organization_id, user_id)
);

-- 5. Performance Indexes
CREATE INDEX idx_org_members_user ON organization_members(user_id);
CREATE INDEX idx_org_members_org_role ON organization_members(organization_id, role);
CREATE INDEX idx_professionals_org ON professionals(organization_id);

-- 6. Enable Row Level Security (RLS)
ALTER TABLE organizations ENABLE ROW LEVEL SECURITY;
ALTER TABLE organization_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE professionals ENABLE ROW LEVEL SECURITY;

-- 7. Grant DML permissions to runtime application role
GRANT SELECT, INSERT, UPDATE, DELETE ON organizations TO smartschedule_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON organization_members TO smartschedule_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON professionals TO smartschedule_app;

-- 8. Explicit permissive RLS policies for smartschedule_app
CREATE POLICY smartschedule_app_organizations
    ON organizations FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);

CREATE POLICY smartschedule_app_org_members
    ON organization_members FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);

CREATE POLICY smartschedule_app_professionals
    ON professionals FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);
