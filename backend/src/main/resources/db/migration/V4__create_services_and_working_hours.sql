-- V4__create_services_and_working_hours.sql
-- Phase 4: Services, Professional-Services Associations, and Working Hours

-- 1. Check prerequisite role smartschedule_app
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app não está provisionada. Provisione-a manualmente antes de executar esta migration.';
    END IF;
END $$;

-- 2. Services table
CREATE TABLE services (
    id               UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID        NOT NULL REFERENCES organizations(id),
    name             VARCHAR(255) NOT NULL,
    description      TEXT,
    image_url        VARCHAR(500),
    price_cents      INT         NOT NULL,
    currency         VARCHAR(3)  NOT NULL DEFAULT 'BRL',
    duration_minutes INT         NOT NULL,
    is_active        BOOLEAN     NOT NULL DEFAULT true,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_services_id_org      UNIQUE (id, organization_id),
    CONSTRAINT chk_services_price      CHECK (price_cents >= 0),
    CONSTRAINT chk_services_duration   CHECK (duration_minutes > 0 AND duration_minutes % 5 = 0),
    CONSTRAINT chk_services_currency   CHECK (currency = 'BRL')
);

-- 3. Professional-Services associative table (composite multi-tenant foreign keys)
CREATE TABLE professional_services (
    professional_id  UUID        NOT NULL,
    service_id       UUID        NOT NULL,
    organization_id  UUID        NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (professional_id, service_id),
    CONSTRAINT fk_prof_services_professional
        FOREIGN KEY (professional_id, organization_id)
        REFERENCES professionals(id, organization_id) ON DELETE CASCADE,
    CONSTRAINT fk_prof_services_service
        FOREIGN KEY (service_id, organization_id)
        REFERENCES services(id, organization_id) ON DELETE CASCADE
);

-- 4. Working hours table (ISO-8601 day: 1=Monday … 7=Sunday, half-open [start, end) semantics)
CREATE TABLE working_hours (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    professional_id UUID        NOT NULL REFERENCES professionals(id) ON DELETE CASCADE,
    day_of_week     INT         NOT NULL,
    start_time      TIME        NOT NULL,
    end_time        TIME        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_working_hours_day  CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_working_hours_time CHECK (start_time < end_time)
);

-- 5. Performance indexes
CREATE INDEX idx_services_org_active     ON services(organization_id, is_active);
CREATE INDEX idx_prof_services_service   ON professional_services(service_id);
CREATE INDEX idx_working_hours_prof_day  ON working_hours(professional_id, day_of_week);

-- 6. Enable Row Level Security
ALTER TABLE services              ENABLE ROW LEVEL SECURITY;
ALTER TABLE professional_services ENABLE ROW LEVEL SECURITY;
ALTER TABLE working_hours         ENABLE ROW LEVEL SECURITY;

-- 7. Grant DML permissions to runtime application role
GRANT SELECT, INSERT, UPDATE, DELETE ON services              TO smartschedule_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON professional_services TO smartschedule_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON working_hours         TO smartschedule_app;

-- 8. Explicit permissive RLS policies for smartschedule_app
CREATE POLICY smartschedule_app_services
    ON services FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);

CREATE POLICY smartschedule_app_prof_services
    ON professional_services FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);

CREATE POLICY smartschedule_app_working_hours
    ON working_hours FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);
