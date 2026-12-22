-- 001_initial_schema.sql
-- MySQL schema for PrayasNow website

CREATE TABLE IF NOT EXISTS users (
  id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
  firebase_uid VARCHAR(128) NOT NULL UNIQUE,
  email VARCHAR(255) NOT NULL,
  username VARCHAR(100),
  display_name VARCHAR(100),
  photo_url VARCHAR(500),
  alias VARCHAR(100) DEFAULT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_users_firebase_uid (firebase_uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exams (
  id VARCHAR(100) PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  short_name VARCHAR(100),
  description TEXT,
  category VARCHAR(50) NOT NULL DEFAULT 'SCHOOL',
  group_name VARCHAR(100),
  icon_name VARCHAR(50) DEFAULT 'quiz',
  color VARCHAR(20) DEFAULT '#6366f1',
  sort_order INT NOT NULL DEFAULT 0,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_exams_category_active (category, is_active, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tests (
  id VARCHAR(100) PRIMARY KEY,
  exam_id VARCHAR(100) NOT NULL,
  title VARCHAR(200) NOT NULL,
  description TEXT,
  type VARCHAR(50) NOT NULL DEFAULT 'PRACTICE',
  duration_minutes INT NOT NULL DEFAULT 0,
  negative_marking_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  sections JSON NOT NULL DEFAULT (JSON_ARRAY()),
  question_count INT NOT NULL DEFAULT 0,
  max_marks INT NOT NULL DEFAULT 0,
  difficulty VARCHAR(20),
  is_published BOOLEAN NOT NULL DEFAULT FALSE,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  scheduled_for TIMESTAMP NULL,
  sort_order INT NOT NULL DEFAULT 0,
  title_hi TEXT,
  description_hi TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_tests_exam_id (exam_id),
  INDEX idx_tests_exam_published (exam_id, is_published, is_active, sort_order),
  FOREIGN KEY (exam_id) REFERENCES exams(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS questions (
  id VARCHAR(100) PRIMARY KEY,
  test_id VARCHAR(100) NOT NULL,
  exam_id VARCHAR(100) NOT NULL,
  section_id VARCHAR(100),
  section_name VARCHAR(200),
  text TEXT NOT NULL,
  options JSON NOT NULL DEFAULT (JSON_ARRAY()),
  correct_option_index INT NOT NULL,
  explanation TEXT,
  points INT NOT NULL DEFAULT 1,
  topic VARCHAR(100),
  difficulty VARCHAR(20) DEFAULT 'MEDIUM',
  order_index INT NOT NULL DEFAULT 0,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  image_url VARCHAR(500),
  text_hi TEXT,
  options_hi JSON DEFAULT (JSON_ARRAY()),
  explanation_hi TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_questions_test_id (test_id),
  INDEX idx_questions_test_active_order (test_id, is_active, order_index),
  INDEX idx_questions_exam_id (exam_id),
  FOREIGN KEY (test_id) REFERENCES tests(id) ON DELETE CASCADE,
  FOREIGN KEY (exam_id) REFERENCES exams(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
