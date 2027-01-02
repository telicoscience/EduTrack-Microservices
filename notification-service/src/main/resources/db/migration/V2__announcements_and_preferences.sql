-- Sprint 33 — Task 33.5 (#119): User delivery preferences (opt-in defaults false for email/push)
-- Managed by Flyway. Never edit after merge to main.

CREATE TABLE IF NOT EXISTS notification_preferences (
    user_id VARCHAR(100) PRIMARY KEY,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    announcements_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    grade_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_opt_in BOOLEAN NOT NULL DEFAULT FALSE,
    push_opt_in BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
