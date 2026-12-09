-- V5: Enhance code_submissions for Milestone 3 Playground while preserving V2 historical data.
-- All historical V2 rows are backfilled strictly as 'LEGACY' without altering passed/stdout/stderr.

ALTER TABLE code_submissions ADD COLUMN stdin_input TEXT NULL;
ALTER TABLE code_submissions ADD COLUMN expected_output TEXT NULL;
ALTER TABLE code_submissions ADD COLUMN status VARCHAR(32) NULL;
ALTER TABLE code_submissions ADD COLUMN test_results_json TEXT NULL;

UPDATE code_submissions
SET status = 'LEGACY'
WHERE status IS NULL;

ALTER TABLE code_submissions
    MODIFY COLUMN status VARCHAR(32) NOT NULL DEFAULT 'LEGACY';

CREATE INDEX idx_code_submissions_user_created ON code_submissions(user_id, created_at);
