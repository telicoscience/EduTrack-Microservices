-- Sprint 31 (#107): Configurable grading scales (POINTS 0..max_score or PERCENTAGE 0..100%)
-- Backward compatible: existing policies retain 0..10 POINTS semantics untouched.
ALTER TABLE grading_policies
    ADD COLUMN IF NOT EXISTS max_score NUMERIC(6, 2) NOT NULL DEFAULT 10.00,
    ADD COLUMN IF NOT EXISTS scale_mode VARCHAR(20) NOT NULL DEFAULT 'POINTS';
