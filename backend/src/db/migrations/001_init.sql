-- 001_init.sql — Phase 1 schema: users, auth tokens, device tokens, reports.
-- gen_random_uuid() is built into PostgreSQL 13+.

CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL UNIQUE,
    phone         VARCHAR(20),
    password_hash TEXT NOT NULL,
    role          VARCHAR(20) NOT NULL CHECK (role IN ('citizen', 'volunteer', 'admin')),
    is_approved   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE refresh_tokens (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE, -- SHA-256 hex of the opaque token
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);

CREATE TABLE device_tokens (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    fcm_token  TEXT NOT NULL UNIQUE,
    platform   VARCHAR(20) NOT NULL DEFAULT 'android' CHECK (platform IN ('android', 'ios', 'web')),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_device_tokens_user_id ON device_tokens (user_id);

CREATE TABLE reports (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    client_uuid           UUID NOT NULL UNIQUE,
    user_id               UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category              VARCHAR(30) NOT NULL CHECK (category IN
                              ('flood', 'fire', 'medical', 'road_blockage', 'missing_person', 'other')),
    description           TEXT NOT NULL,
    location              GEOGRAPHY(Point, 4326) NOT NULL,
    priority_score        INT NOT NULL DEFAULT 0,
    status                VARCHAR(20) NOT NULL DEFAULT 'submitted' CHECK (status IN
                              ('submitted', 'under_review', 'assigned', 'in_progress', 'resolved', 'rejected', 'flagged')),
    is_flagged            BOOLEAN NOT NULL DEFAULT FALSE,
    -- Volunteer currently responsible for the report (set by admins when assigning).
    assigned_volunteer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_reports_location ON reports USING GIST (location);
CREATE INDEX idx_reports_status ON reports (status);
CREATE INDEX idx_reports_user_id ON reports (user_id);
CREATE INDEX idx_reports_assigned_volunteer_id ON reports (assigned_volunteer_id);

CREATE TABLE report_images (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id  UUID NOT NULL REFERENCES reports(id) ON DELETE CASCADE,
    file_path  TEXT NOT NULL, -- file name relative to the uploads directory
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_report_images_report_id ON report_images (report_id);

CREATE TABLE report_status_history (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id  UUID NOT NULL REFERENCES reports(id) ON DELETE CASCADE,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    old_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    note       TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_report_status_history_report_id ON report_status_history (report_id);

-- Keep reports.updated_at current on every UPDATE.
CREATE OR REPLACE FUNCTION set_updated_at() RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_reports_updated_at
    BEFORE UPDATE ON reports
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
