-- 005_analytics_and_perf_indexes.sql — Phase 4 performance indexes for responder feed & admin analytics.

CREATE INDEX IF NOT EXISTS idx_reports_status_priority_created
    ON reports (status, priority_score DESC, created_at ASC);

CREATE INDEX IF NOT EXISTS idx_reports_category_status_priority
    ON reports (category, status, priority_score DESC, created_at ASC);

CREATE INDEX IF NOT EXISTS idx_reports_created_at
    ON reports (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_report_status_history_report_status_created
    ON report_status_history (report_id, new_status, created_at ASC);

CREATE INDEX IF NOT EXISTS idx_users_role_approved
    ON users (role, is_approved);
