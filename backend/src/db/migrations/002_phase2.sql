-- 002_phase2.sql — Phase 2 schema: facilities, announcements, assignments.

CREATE TABLE facilities (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(150) NOT NULL,
    type       VARCHAR(30) NOT NULL CHECK (type IN ('shelter', 'hospital', 'relief_center')),
    location   GEOGRAPHY(Point, 4326) NOT NULL,
    address    TEXT,
    capacity   INT CHECK (capacity IS NULL OR capacity >= 0),
    phone      VARCHAR(30),
    is_active  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_facilities_location ON facilities USING GIST (location);
CREATE INDEX idx_facilities_type ON facilities (type);

CREATE TRIGGER trg_facilities_updated_at
    BEFORE UPDATE ON facilities
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE announcements (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title        VARCHAR(200) NOT NULL,
    body         TEXT NOT NULL,
    severity     VARCHAR(20) NOT NULL DEFAULT 'info' CHECK (severity IN ('info', 'warning', 'critical')),
    created_by   UUID REFERENCES users(id) ON DELETE SET NULL,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    published_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_announcements_published ON announcements (is_published, published_at DESC, created_at DESC);

CREATE TABLE assignments (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id    UUID NOT NULL UNIQUE REFERENCES reports(id) ON DELETE CASCADE,
    volunteer_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    accepted_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_assignments_volunteer_id ON assignments (volunteer_id);

-- Backfill assignments for any reports that already have an assigned volunteer.
INSERT INTO assignments (report_id, volunteer_id, accepted_at)
SELECT id, assigned_volunteer_id, updated_at
FROM reports
WHERE assigned_volunteer_id IS NOT NULL
ON CONFLICT (report_id) DO NOTHING;
