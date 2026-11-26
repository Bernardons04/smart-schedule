-- V5__create_time_off_and_bookings.sql
-- Phase 5: Time Off and Bookings tables with GiST Exclusion Constraint and RLS

-- 1. Check prerequisite role smartschedule_app
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app não está provisionada. Provisione-a manualmente antes de executar esta migration.';
    END IF;
END $$;

-- 2. Time Off table
CREATE TABLE time_off (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL REFERENCES organizations(id),
    professional_id UUID        NOT NULL,
    start_date_time TIMESTAMPTZ NOT NULL,
    end_date_time   TIMESTAMPTZ NOT NULL,
    reason          VARCHAR(255),
    created_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_time_off_dates CHECK (start_date_time < end_date_time),
    CONSTRAINT fk_time_off_professional
        FOREIGN KEY (professional_id, organization_id)
        REFERENCES professionals(id, organization_id) ON DELETE CASCADE
);

-- 3. Bookings table
CREATE TABLE bookings (
    id                        UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id           UUID         NOT NULL REFERENCES organizations(id),
    professional_id           UUID         NOT NULL,
    service_id                UUID         NOT NULL,
    customer_user_id          UUID         NOT NULL REFERENCES users(id),
    start_time                TIMESTAMPTZ  NOT NULL,
    end_time                  TIMESTAMPTZ  NOT NULL,
    price_cents_snapshot      INT          NOT NULL,
    service_name_snapshot     VARCHAR(255) NOT NULL,
    duration_minutes_snapshot INT          NOT NULL,
    status                    VARCHAR(20)  NOT NULL,
    canceled_at               TIMESTAMPTZ,
    canceled_by_user_id       UUID         REFERENCES users(id),
    created_at                TIMESTAMPTZ  NOT NULL,
    updated_at                TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_bookings_status
        CHECK (status IN ('CONFIRMED', 'COMPLETED', 'NO_SHOW', 'CANCELED')),
    CONSTRAINT chk_bookings_time
        CHECK (start_time < end_time),
    CONSTRAINT chk_bookings_price
        CHECK (price_cents_snapshot >= 0),
    CONSTRAINT chk_bookings_duration
        CHECK (duration_minutes_snapshot > 0 AND duration_minutes_snapshot % 5 = 0),
    CONSTRAINT fk_bookings_professional
        FOREIGN KEY (professional_id, organization_id)
        REFERENCES professionals(id, organization_id),
    CONSTRAINT fk_bookings_service
        FOREIGN KEY (service_id, organization_id)
        REFERENCES services(id, organization_id),
    CONSTRAINT no_overlapping_confirmed_bookings EXCLUDE USING gist (
        professional_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    ) WHERE (status IN ('CONFIRMED', 'COMPLETED', 'NO_SHOW'))
);

-- 4. Performance Indexes
CREATE INDEX idx_bookings_org_status_start  ON bookings(organization_id, status, start_time);
CREATE INDEX idx_bookings_prof_start_end    ON bookings(professional_id, start_time, end_time);
CREATE INDEX idx_bookings_customer_start    ON bookings(customer_user_id, start_time);
CREATE INDEX idx_time_off_prof_dates        ON time_off(professional_id, start_date_time, end_date_time);
CREATE INDEX idx_time_off_org               ON time_off(organization_id);

-- 5. Enable Row Level Security (RLS)
ALTER TABLE time_off ENABLE ROW LEVEL SECURITY;
ALTER TABLE bookings ENABLE ROW LEVEL SECURITY;

-- 6. Grant DML permissions to runtime application role
GRANT SELECT, INSERT, UPDATE, DELETE ON time_off TO smartschedule_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON bookings TO smartschedule_app;

-- 7. Explicit permissive RLS policies for smartschedule_app
CREATE POLICY smartschedule_app_time_off
    ON time_off FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);

CREATE POLICY smartschedule_app_bookings
    ON bookings FOR ALL TO smartschedule_app USING (true) WITH CHECK (true);
