require('dotenv').config();
const express = require('express');
const cors = require('cors');
const helmet = require('helmet');
const { initFirebase } = require('./models/firebase');
const { getAuth, getAuthError } = require('./models/firebase');
const { query, pool } = require('./models/db');
const { requireAuth, optionalAuth } = require('./middleware/auth');
const fs = require('fs');
const path = require('path');
const { randomUUID } = require('crypto');

const app = express();
const PORT = process.env.PORT || 3000;

// Firebase config injected into the frontend
const FIREBASE_CONFIG = {
  apiKey: process.env.FIREBASE_API_KEY || '',
  authDomain: process.env.FIREBASE_AUTH_DOMAIN || '',
  projectId: process.env.FIREBASE_PROJECT_ID || '',
  appId: process.env.FIREBASE_APP_ID || '',
};
const API_BASE = process.env.API_BASE || `http://localhost:${PORT}`;

app.use(helmet({
  contentSecurityPolicy: {
    directives: {
      // The SPA uses inline scripts and inline onclick handlers, and loads
      // the Firebase SDK from gstatic.
      'script-src': ["'self'", "'unsafe-inline'", 'https://www.gstatic.com'],
      'script-src-attr': ["'unsafe-inline'"],
      // Firebase Auth talks to Google APIs.
      'connect-src': ["'self'", 'https://*.googleapis.com', 'https://*.google.com', 'https://*.firebaseio.com', 'wss://*.firebaseio.com'],
      // Google sign-in popup / Firebase Auth iframe.
      'frame-src': ["'self'", 'https://*.firebaseapp.com', 'https://accounts.google.com'],
      'img-src': ["'self'", 'data:', 'https:'],
    },
  },
  // Required so the Firebase Google sign-in popup can postMessage back.
  crossOriginOpenerPolicy: { policy: 'same-origin-allow-popups' },
}));
app.use(cors({
  origin: process.env.CORS_ORIGIN || '*',
  credentials: true,
}));
app.use(express.json({ limit: '2mb' }));
app.use(express.urlencoded({ extended: true }));

// ---------- snake_case <-> camelCase conversion ----------
function toCamelCase(str) {
  return str.replace(/[_ -](.)/g, (_, c) => c.toUpperCase());
}
function toSnakeCase(str) {
  return str.replace(/[A-Z]/g, (c) => `_${c.toLowerCase()}`);
}
function camelize(value) {
  // Only the column names of a row are renamed. Nested values (payload_json, options,
  // sections) are opaque data owned by the clients and must round-trip byte-for-byte:
  // answers are keyed by question id, and camelizing those keys silently loses them.
  if (Array.isArray(value)) return value.map(camelize);
  if (value !== null && typeof value === 'object' && !Buffer.isBuffer(value) && !(value instanceof Date)) {
    const out = {};
    for (const [k, v] of Object.entries(value)) {
      out[toCamelCase(k)] = v;
    }
    return out;
  }
  return value;
}
async function queryCamel(text, params) {
  const res = await query(text, params);
  return { ...res, rows: res.rows.map(camelize) };
}

// ============================================================
// AUTH (Firebase ID token verification)
// ============================================================

// Verify a Firebase ID token and ensure the user record exists locally.
app.post('/api/auth/verify', requireAuth, async (req, res) => {
  const { uid, email, name, picture, emailVerified } = req.firebaseUser;

  // Only verified email addresses are registered.
  if (!emailVerified) {
    return res.status(403).json({ error: 'Email not verified. Verify your email before signing in.' });
  }

  // Upsert local user record (MySQL: ON DUPLICATE KEY UPDATE)
  await query(
    `INSERT INTO users (firebase_uid, email, display_name, photo_url, username)
     VALUES (?, ?, ?, ?, ?)
     ON DUPLICATE KEY UPDATE
       email = VALUES(email),
       display_name = VALUES(display_name),
       photo_url = VALUES(photo_url),
       updated_at = NOW()`,
    [uid, email || '', name || '', picture || '', email ? email.split('@')[0] : 'user']
  );

  const me = await queryCamel(
    `SELECT u.*, EXISTS (SELECT 1 FROM admins a WHERE a.user_id = u.id) AS is_admin
     FROM users u WHERE u.firebase_uid = ?`,
    [uid]
  );

  // MySQL returns EXISTS() as 0/1; clients (the Android app in particular) expect a boolean.
  const user = me.rows[0];
  if (user) user.isAdmin = !!user.isAdmin;
  res.json({ user, token: null });
});

// Get current user profile
app.get('/api/auth/me', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { rows } = await queryCamel(
    `SELECT u.*, EXISTS (SELECT 1 FROM admins a WHERE a.user_id = u.id) AS is_admin
     FROM users u WHERE u.firebase_uid = ?`,
    [uid]
  );
  if (rows.length === 0) return res.status(404).json({ error: 'User not found' });
  const user = rows[0];
  user.isAdmin = !!user.isAdmin;
  res.json({ user });
});

// Update profile (allowlisted fields only)
app.patch('/api/auth/profile', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { display_name, photo_url, alias } = req.body || {};
  const fields = [];
  const values = [];
  if (display_name !== undefined) { fields.push('display_name = ?'); values.push(display_name); }
  if (photo_url !== undefined) { fields.push('photo_url = ?'); values.push(photo_url); }
  if (alias !== undefined) { fields.push('alias = ?'); values.push(alias); }
  if (fields.length === 0) return res.status(400).json({ error: 'No fields to update' });
  fields.push('updated_at = NOW()');
  values.push(uid);
  await query(
    `UPDATE users SET ${fields.join(', ')} WHERE firebase_uid = ?`,
    values
  );
  res.json({ ok: true });
});

// ---------- Email verification (sent from support@, not Firebase's noreply@) ----------

/**
 * Sends the verification email through the site's own mailbox.
 *
 * Firebase's built-in email always comes from noreply@<project>.firebaseapp.com, so the
 * link is generated with the Admin SDK and delivered here from MAIL_FROM instead.
 * The link itself is Firebase's action link; its continue URL brings the student back
 * to this site after verifying.
 */
app.post('/api/auth/send-verification', requireAuth, async (req, res) => {
  const { email, emailVerified } = req.firebaseUser;
  if (!email) return res.status(400).json({ error: 'This account has no email address.' });
  if (emailVerified) return res.json({ ok: true, alreadyVerified: true });

  const auth = getAuth();
  if (!auth) return res.status(503).json({ error: getAuthError() || 'Firebase Auth not configured.' });

  if (!process.env.SMTP_HOST) {
    return res.status(503).json({
      error: 'Email sending is not configured. Set SMTP_HOST, SMTP_USER, SMTP_PASS and MAIL_FROM in .env.'
    });
  }

  const link = await auth.generateEmailVerificationLink(email, {
    url: `${API_BASE}/#login`,
    handleCodeInApp: false,
  });

  const nodemailer = require('nodemailer');
  const transport = nodemailer.createTransport({
    host: process.env.SMTP_HOST,
    port: Number(process.env.SMTP_PORT || 587),
    secure: String(process.env.SMTP_SECURE || '').toLowerCase() === 'true',
    auth: process.env.SMTP_USER
      ? { user: process.env.SMTP_USER, pass: process.env.SMTP_PASS }
      : undefined,
  });
  const from = process.env.MAIL_FROM || 'support@shutterspeedlabs.com';
  await transport.sendMail({
    from: `PrayasNow <${from}>`,
    to: email,
    subject: 'Verify your PrayasNow email',
    text: [
      'Welcome to PrayasNow!',
      '',
      'Confirm your email address by opening this link:',
      link,
      '',
      'If you did not create an account, you can ignore this email.'
    ].join('\n'),
    html: '<p>Welcome to PrayasNow!</p><p>Confirm your email address:</p>' +
      `<p><a href="${link}">Verify my email</a></p>` +
      '<p>If you did not create an account, you can ignore this email.</p>',
  });
  res.json({ ok: true });
});

// ============================================================
// CONTENT CATALOGUE (public to signed-in users)
// ============================================================

// List all active exams
app.get('/api/exams', optionalAuth, async (req, res) => {
  const { rows } = await queryCamel(
    `SELECT * FROM exams WHERE is_active = TRUE ORDER BY sort_order, name`
  );
  res.json({ exams: rows });
});

// Get one exam by id
app.get('/api/exams/:examId', optionalAuth, async (req, res) => {
  const { examId } = req.params;
  const { rows } = await queryCamel('SELECT * FROM exams WHERE id = ? AND is_active = TRUE', [examId]);
  if (rows.length === 0) return res.status(404).json({ error: 'Exam not found' });
  res.json({ exam: rows[0] });
});

// List published tests for an exam
app.get('/api/exams/:examId/tests', optionalAuth, async (req, res) => {
  const { examId } = req.params;
  const { rows } = await queryCamel(
    `SELECT * FROM tests WHERE exam_id = ? AND is_active = TRUE AND is_published = TRUE
     ORDER BY sort_order, title`,
    [examId]
  );
  res.json({ tests: rows });
});

// Get one test by id (without questions)
app.get('/api/tests/:testId', optionalAuth, async (req, res) => {
  const { testId } = req.params;
  const { rows } = await queryCamel('SELECT * FROM tests WHERE id = ? AND is_active = TRUE', [testId]);
  if (rows.length === 0) return res.status(404).json({ error: 'Test not found' });
  res.json({ test: rows[0] });
});

// Get active questions for a test
app.get('/api/tests/:testId/questions', optionalAuth, async (req, res) => {
  const { testId } = req.params;
  const { rows } = await queryCamel(
    `SELECT * FROM questions WHERE test_id = ? AND is_active = TRUE
     ORDER BY section_id, order_index`,
    [testId]
  );
  res.json({ questions: rows });
});

// ============================================================
// USER DATA (auth required, strictly isolated by firebase_uid)
// ============================================================

async function getUserId(uid) {
  const { rows } = await queryCamel('SELECT id FROM users WHERE firebase_uid = ?', [uid]);
  return rows[0] || null;
}

// Get user's attempts for a test
app.get('/api/user/attempts', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId } = req.query;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  let sql = `SELECT * FROM user_attempts WHERE user_id = ?`;
  const params = [user.id];
  if (testId) {
    sql += ` AND test_id = ?`;
    params.push(testId);
  }
  sql += ` ORDER BY submitted_at DESC`;
  const { rows } = await queryCamel(sql, params);
  res.json({ attempts: rows });
});

// Get one attempt
app.get('/api/user/attempts/:attemptId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { attemptId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    'SELECT * FROM user_attempts WHERE id = ? AND user_id = ?',
    [attemptId, user.id]
  );
  if (rows.length === 0) return res.status(404).json({ error: 'Attempt not found' });
  res.json({ attempt: rows[0] });
});

// Submit an attempt (write-once)
app.post('/api/user/attempts', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId, examId, mode, scoreHundredths, maxScoreHundredths, correctCount, totalQuestions, payload } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  // The id column has no database default, so the row id is generated here and used to
  // read the created row back (insertId is meaningless for a CHAR(36) key).
  const attemptId = randomUUID();
  await query(
    `INSERT INTO user_attempts (id, user_id, test_id, exam_id, mode, score_hundredths, max_score_hundredths, correct_count, total_questions, payload_json)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    [attemptId, user.id, testId, examId, mode || 'PRACTICE', scoreHundredths || 0, maxScoreHundredths || 0, correctCount || 0, totalQuestions || 0, JSON.stringify(payload || {})]
  );
  const { rows: attemptRows } = await queryCamel('SELECT * FROM user_attempts WHERE id = ?', [attemptId]);
  res.status(201).json({ attempt: attemptRows[0] });
});

// Get user's active session for a test
app.get('/api/user/sessions/:testId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    'SELECT * FROM user_sessions WHERE user_id = ? AND test_id = ?',
    [user.id, testId]
  );
  res.json({ session: rows[0] || null });
});

// Save/update a session (upsert)
app.post('/api/user/sessions', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId, examId, mode, state, payload } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query(
    `INSERT INTO user_sessions (id, user_id, test_id, exam_id, mode, state, payload_json, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
     ON DUPLICATE KEY UPDATE
       exam_id = VALUES(exam_id),
       mode = VALUES(mode),
       state = VALUES(state),
       payload_json = VALUES(payload_json),
       updated_at = NOW()`,
    [randomUUID(), user.id, testId, examId, mode || 'PRACTICE', state || 'IN_PROGRESS', JSON.stringify(payload || {})]
  );
  const { rows } = await queryCamel(
    'SELECT * FROM user_sessions WHERE user_id = ? AND test_id = ?',
    [user.id, testId]
  );
  res.json({ session: rows[0] });
});

// Delete a session (reset)
app.delete('/api/user/sessions/:testId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query('DELETE FROM user_sessions WHERE user_id = ? AND test_id = ?', [user.id, testId]);
  res.json({ ok: true });
});

// Get user's bookmarks
app.get('/api/user/bookmarks', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    `SELECT b.question_id AS questionId, b.test_id AS testId, b.created_at AS createdAt, b.payload_json AS payloadJson,
            q.text, q.options, q.correct_option_index AS correctOptionIndex, q.explanation, q.test_id AS questionTestId
     FROM user_bookmarks b
     JOIN questions q ON q.id = b.question_id
     WHERE b.user_id = ?
     ORDER BY b.created_at DESC`,
    [user.id]
  );
  res.json({ bookmarks: rows });
});

// Add/update a bookmark
app.post('/api/user/bookmarks', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { questionId, testId, payload } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query(
    `INSERT INTO user_bookmarks (id, user_id, question_id, test_id, created_at, payload_json)
     VALUES (?, ?, ?, ?, NOW(), ?)
     ON DUPLICATE KEY UPDATE
       test_id = VALUES(test_id),
       payload_json = VALUES(payload_json)`,
    [randomUUID(), user.id, questionId, testId, JSON.stringify(payload || {})]
  );
  const { rows } = await queryCamel(
    'SELECT * FROM user_bookmarks WHERE user_id = ? AND question_id = ?',
    [user.id, questionId]
  );
  res.json({ bookmark: rows[0] });
});

// Remove a bookmark
app.delete('/api/user/bookmarks/:questionId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { questionId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query('DELETE FROM user_bookmarks WHERE user_id = ? AND question_id = ?', [user.id, questionId]);
  res.json({ ok: true });
});

// Get user's notes
app.get('/api/user/notes', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    'SELECT * FROM user_notes WHERE user_id = ? ORDER BY updated_at DESC',
    [user.id]
  );
  res.json({ notes: rows });
});

// Save/update a note
app.post('/api/user/notes', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { questionId, payload } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query(
    `INSERT INTO user_notes (user_id, question_id, updated_at, payload_json)
     VALUES (?, ?, NOW(), ?)
     ON DUPLICATE KEY UPDATE
       updated_at = NOW(),
       payload_json = VALUES(payload_json)`,
    [user.id, questionId, JSON.stringify(payload || {})]
  );
  const { rows } = await queryCamel(
    'SELECT * FROM user_notes WHERE user_id = ? AND question_id = ?',
    [user.id, questionId]
  );
  res.json({ note: rows[0] });
});

// Delete a note
app.delete('/api/user/notes/:questionId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { questionId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query('DELETE FROM user_notes WHERE user_id = ? AND question_id = ?', [user.id, questionId]);
  res.json({ ok: true });
});

// Get user's downloads
app.get('/api/user/downloads', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    'SELECT * FROM user_downloads WHERE user_id = ? ORDER BY downloaded_at DESC',
    [user.id]
  );
  res.json({ downloads: rows });
});

// Mark a test as downloaded
app.post('/api/user/downloads', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId, examId, questionCount } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query(
    `INSERT INTO user_downloads (id, user_id, test_id, exam_id, question_count, downloaded_at)
     VALUES (?, ?, ?, ?, ?, NOW())
     ON DUPLICATE KEY UPDATE
       exam_id = VALUES(exam_id),
       question_count = VALUES(question_count),
       downloaded_at = NOW()`,
    [randomUUID(), user.id, testId, examId, questionCount || 0]
  );
  const { rows } = await queryCamel(
    'SELECT * FROM user_downloads WHERE user_id = ? AND test_id = ?',
    [user.id, testId]
  );
  res.json({ download: rows[0] });
});

// Remove a download
app.delete('/api/user/downloads/:testId', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { testId } = req.params;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  await query('DELETE FROM user_downloads WHERE user_id = ? AND test_id = ?', [user.id, testId]);
  res.json({ ok: true });
});

// ============================================================
// LEADERBOARDS (read-only, computed from attempts)
// ============================================================

app.get('/api/leaderboard/:examId', optionalAuth, async (req, res) => {
  const { examId } = req.params;
  const { rows } = await queryCamel(
    `SELECT u.alias,
            ua.test_id,
            MAX(ua.score_hundredths) AS best_score_hundredths,
            MAX(ua.max_score_hundredths) AS max_score_hundredths,
            ROUND(100.0 * MAX(ua.score_hundredths) / NULLIF(MAX(ua.max_score_hundredths), 0), 2) AS best_percent,
            COUNT(*) AS attempts,
            MAX(ua.submitted_at) AS updated_at
     FROM user_attempts ua
     JOIN users u ON u.id = ua.user_id
     WHERE ua.exam_id = ? AND ua.mode = 'EXAM'
     GROUP BY u.id, u.alias
     ORDER BY best_percent DESC NULLS LAST, attempts ASC
     LIMIT 100`,
    [examId]
  );
  res.json({ entries: rows });
});

app.get('/api/leaderboard/:examId/weekly', optionalAuth, async (req, res) => {
  const { examId } = req.params;
  const { rows } = await queryCamel(
    `SELECT u.alias,
            MAX(ua.score_hundredths) AS best_score_hundredths,
            MAX(ua.max_score_hundredths) AS max_score_hundredths,
            ROUND(100.0 * MAX(ua.score_hundredths) / NULLIF(MAX(ua.max_score_hundredths), 0), 2) AS best_percent,
            COUNT(*) AS attempts,
            MAX(ua.submitted_at) AS updated_at
     FROM user_attempts ua
     JOIN users u ON u.id = ua.user_id
     WHERE ua.exam_id = ? AND ua.mode = 'EXAM'
       AND ua.submitted_at >= NOW() - INTERVAL 7 DAY
     GROUP BY u.id, u.alias
     ORDER BY best_percent DESC NULLS LAST, attempts ASC
     LIMIT 100`,
    [examId]
  );
  res.json({ entries: rows });
});

// ============================================================
// QUESTION REPORTS (auth required, owner-isolated)
// ============================================================

app.get('/api/user/reports', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const { rows } = await queryCamel(
    'SELECT * FROM question_reports WHERE user_id = ? ORDER BY created_at DESC',
    [user.id]
  );
  res.json({ reports: rows });
});

app.post('/api/user/reports', requireAuth, async (req, res) => {
  const { uid } = req.firebaseUser;
  const { questionId, testId, reason, comment } = req.body || {};
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });

  const reportId = randomUUID();
  await query(
    `INSERT INTO question_reports (id, user_id, question_id, test_id, status, reason, comment, created_at)
     VALUES (?, ?, ?, ?, 'OPEN', ?, ?, NOW())`,
    [reportId, user.id, questionId, testId, reason, comment]
  );
  const { rows: reportRows } = await queryCamel('SELECT * FROM question_reports WHERE id = ?', [reportId]);
  res.json({ report: reportRows[0] });
});

// ============================================================
// ADMIN (admin-only)
// ============================================================

async function requireAdmin(req, res, next) {
  const { uid } = req.firebaseUser;
  const user = await getUserId(uid);
  if (!user) return res.status(404).json({ error: 'User not found' });
  const { rows } = await queryCamel('SELECT 1 FROM admins WHERE user_id = ?', [user.id]);
  if (rows.length === 0) return res.status(403).json({ error: 'Admin access required' });
  req.adminUser = user;
  return next();
}

// List all exams (admin sees inactive too)
app.get('/api/admin/exams', requireAuth, requireAdmin, async (req, res) => {
  const { rows } = await queryCamel('SELECT * FROM exams ORDER BY sort_order, name');
  res.json({ exams: rows });
});

// Save an exam
app.post('/api/admin/exams', requireAuth, requireAdmin, async (req, res) => {
  const { id, name, shortName, description, category, groupName, iconName, color, sortOrder, isActive } = req.body || {};
  await query(
    `INSERT INTO exams (id, name, short_name, description, category, group_name, icon_name, color, sort_order, is_active, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
     ON DUPLICATE KEY UPDATE
       name = VALUES(name), short_name = VALUES(short_name), description = VALUES(description),
       category = VALUES(category), group_name = VALUES(group_name), icon_name = VALUES(icon_name),
       color = VALUES(color), sort_order = VALUES(sort_order), is_active = VALUES(is_active), updated_at = NOW()`,
    [id, name, shortName, description, category, groupName, iconName, color, sortOrder, isActive]
  );
  res.json({ ok: true });
});

// Delete an exam (admin)
app.delete('/api/admin/exams/:examId', requireAuth, requireAdmin, async (req, res) => {
  const { examId } = req.params;
  await query('DELETE FROM exams WHERE id = ?', [examId]);
  res.json({ ok: true });
});

// Save a test
app.post('/api/admin/tests', requireAuth, requireAdmin, async (req, res) => {
  const { id, examId, title, description, type, durationMinutes, negativeMarkingPercent, sections, questionCount, maxMarks, difficulty, isPublished, isActive, sortOrder, titleHi, descriptionHi } = req.body || {};
  await query(
    `INSERT INTO tests (id, exam_id, title, description, type, duration_minutes, negative_marking_percent, sections, question_count, max_marks, difficulty, is_published, is_active, sort_order, title_hi, description_hi, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
     ON DUPLICATE KEY UPDATE
       exam_id = VALUES(exam_id), title = VALUES(title), description = VALUES(description),
       type = VALUES(type), duration_minutes = VALUES(duration_minutes),
       negative_marking_percent = VALUES(negative_marking_percent), sections = VALUES(sections),
       question_count = VALUES(question_count), max_marks = VALUES(max_marks), difficulty = VALUES(difficulty),
       is_published = VALUES(is_published), is_active = VALUES(is_active), sort_order = VALUES(sort_order),
       title_hi = VALUES(title_hi), description_hi = VALUES(description_hi), updated_at = NOW()`,
    [id, examId, title, description, type, durationMinutes, negativeMarkingPercent, JSON.stringify(sections || []), questionCount, maxMarks, difficulty, isPublished, isActive, sortOrder, titleHi, descriptionHi]
  );
  res.json({ ok: true });
});

// Save a question
app.post('/api/admin/questions', requireAuth, requireAdmin, async (req, res) => {
  const {
    id, testId, examId, sectionId, sectionName, text, options, correctOptionIndex,
    explanation, points, topic, difficulty, orderIndex, isActive, imageUrl,
    textHi, optionsHi, explanationHi
  } = req.body || {};
  await query(
    `INSERT INTO questions (id, test_id, exam_id, section_id, section_name, text, options, correct_option_index, explanation, points, topic, difficulty, order_index, is_active, image_url, text_hi, options_hi, explanation_hi, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
     ON DUPLICATE KEY UPDATE
       test_id = VALUES(test_id), exam_id = VALUES(exam_id), section_id = VALUES(section_id),
       section_name = VALUES(section_name), text = VALUES(text), options = VALUES(options),
       correct_option_index = VALUES(correct_option_index), explanation = VALUES(explanation),
       points = VALUES(points), topic = VALUES(topic), difficulty = VALUES(difficulty),
       order_index = VALUES(order_index), is_active = VALUES(is_active), image_url = VALUES(image_url),
       text_hi = VALUES(text_hi), options_hi = VALUES(options_hi), explanation_hi = VALUES(explanation_hi),
       updated_at = NOW()`,
    [id, testId, examId, sectionId, sectionName, text, JSON.stringify(options || []), correctOptionIndex, explanation, points, topic, difficulty, orderIndex, isActive, imageUrl, textHi, JSON.stringify(optionsHi || []), explanationHi]
  );
  res.json({ ok: true });
});

// ============================================================
// Frontend (static SPA) — serves the testbook-like web app
// ============================================================
const PUBLIC_DIR = path.join(__dirname, '..', 'public');

function renderIndex(req, res) {
  let html = fs.readFileSync(path.join(PUBLIC_DIR, 'index.html'), 'utf8');
  html = html.replace('%%FIREBASE_API_KEY%%', FIREBASE_CONFIG.apiKey)
    .replace('%%FIREBASE_AUTH_DOMAIN%%', FIREBASE_CONFIG.authDomain)
    .replace('%%FIREBASE_PROJECT_ID%%', FIREBASE_CONFIG.projectId)
    .replace('%%FIREBASE_APP_ID%%', FIREBASE_CONFIG.appId)
    .replace('%%API_BASE%%', API_BASE);
  res.send(html);
}

// The SPA shell needs the Firebase config injected, so it must go through
// renderIndex instead of being served as a raw static file.
app.get(['/', '/index.html'], renderIndex);
app.use(express.static(PUBLIC_DIR, { index: false }));

app.get('/*', (req, res) => {
  if (req.path.startsWith('/api/')) return res.status(404).json({ error: 'Not found' });
  renderIndex(req, res);
});

// Start server
initFirebase();
app.listen(PORT, () => {
  // eslint-disable-next-line no-console
  console.log(`[server] PrayasNow API listening on http://localhost:${PORT}`);
});

module.exports = app;
