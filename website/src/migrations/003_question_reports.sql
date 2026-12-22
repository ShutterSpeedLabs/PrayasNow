-- 003_question_reports.sql
-- Question reports: students flag a question; admins review. Owner-isolated.
-- (Foreign keys added in 004_foreign_keys.sql)

CREATE TABLE IF NOT EXISTS question_reports (
  id CHAR(36) PRIMARY KEY,
  user_id CHAR(36) NOT NULL,
  question_id VARCHAR(100) NOT NULL,
  test_id VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  reason TEXT NOT NULL,
  comment TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_question_reports_user (user_id),
  INDEX idx_question_reports_question (question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
