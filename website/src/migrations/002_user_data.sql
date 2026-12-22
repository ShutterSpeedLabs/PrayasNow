-- 002_user_data.sql
-- Per-user data tables, isolated by firebase_uid
-- (Foreign keys added in 004_foreign_keys.sql)

CREATE TABLE IF NOT EXISTS user_sessions (
  id CHAR(36) PRIMARY KEY,
  user_id CHAR(36) NOT NULL,
  test_id VARCHAR(100) NOT NULL,
  exam_id VARCHAR(100) NOT NULL,
  mode VARCHAR(20) NOT NULL DEFAULT 'PRACTICE',
  state VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  payload_json JSON NOT NULL DEFAULT '{}',
  UNIQUE KEY uk_user_sessions_user_test (user_id, test_id),
  INDEX idx_user_sessions_user_test (user_id, test_id),
  INDEX idx_user_sessions_user_state (user_id, state, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_attempts (
  id CHAR(36) PRIMARY KEY,
  user_id CHAR(36) NOT NULL,
  test_id VARCHAR(100) NOT NULL,
  exam_id VARCHAR(100) NOT NULL,
  mode VARCHAR(20) NOT NULL DEFAULT 'PRACTICE',
  submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  score_hundredths INT NOT NULL DEFAULT 0,
  max_score_hundredths INT NOT NULL DEFAULT 0,
  correct_count INT NOT NULL DEFAULT 0,
  total_questions INT NOT NULL DEFAULT 0,
  payload_json JSON NOT NULL DEFAULT '{}',
  INDEX idx_user_attempts_user_test (user_id, test_id),
  INDEX idx_user_attempts_user_submitted (user_id, submitted_at DESC),
  INDEX idx_user_attempts_test_submitted (test_id, submitted_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_bookmarks (
  id CHAR(36) PRIMARY KEY,
  user_id CHAR(36) NOT NULL,
  question_id VARCHAR(100) NOT NULL,
  test_id VARCHAR(100) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  payload_json JSON NOT NULL DEFAULT '{}',
  UNIQUE KEY uk_user_bookmarks_user_question (user_id, question_id),
  INDEX idx_user_bookmarks_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_notes (
  user_id CHAR(36) NOT NULL,
  question_id VARCHAR(100) NOT NULL,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  payload_json JSON NOT NULL DEFAULT '{}',
  PRIMARY KEY (user_id, question_id),
  INDEX idx_user_notes_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_downloads (
  id CHAR(36) PRIMARY KEY,
  user_id CHAR(36) NOT NULL,
  test_id VARCHAR(100) NOT NULL,
  exam_id VARCHAR(100) NOT NULL,
  question_count INT NOT NULL DEFAULT 0,
  downloaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_downloads_user_test (user_id, test_id),
  INDEX idx_user_downloads_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admins (
  user_id CHAR(36) PRIMARY KEY,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
