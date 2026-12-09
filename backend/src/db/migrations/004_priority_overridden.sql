-- 004_priority_overridden.sql — Phase 3 Steps C & D: manual priority override flag & feed index.

ALTER TABLE reports
    ADD COLUMN IF NOT EXISTS priority_overridden BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_reports_priority_created
    ON reports (priority_score DESC, created_at ASC);
