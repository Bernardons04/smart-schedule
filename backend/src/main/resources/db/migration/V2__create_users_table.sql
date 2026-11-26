-- V2: Create users table, enforce normalized email constraint, and configure RLS

-- 1. Check if smartschedule_app role exists
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'smartschedule_app') THEN
        RAISE EXCEPTION 'Role smartschedule_app does not exist. Please provision it administratively before running migrations.';
    END IF;
END $$;

-- 2. Grant USAGE on public schema
GRANT USAGE ON SCHEMA public TO smartschedule_app;

-- 3. Create users table
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auth_id UUID UNIQUE,
    email VARCHAR(255) UNIQUE NOT NULL,
    name VARCHAR(255),
    avatar_url VARCHAR(1024),
    phone VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_users_email_normalized CHECK (email = LOWER(TRIM(email)))
);

-- 4. Enable Row Level Security (RLS)
ALTER TABLE users ENABLE ROW LEVEL SECURITY;

-- 5. Grant DML permissions and configure explicit policy for application role
GRANT SELECT, INSERT, UPDATE, DELETE ON users TO smartschedule_app;

CREATE POLICY users_smartschedule_app_policy
    ON users
    FOR ALL
    TO smartschedule_app
    USING (true)
    WITH CHECK (true);
