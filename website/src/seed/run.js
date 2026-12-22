/**
 * Content migration script for PrayasNow website.
 *
 * Imports question banks from:
 *   1. qt_admin_tool/csv_exports/ (CSV per chapter)
 *   2. app/src/main/assets/*.json (bundled packs: exams > tests > questions)
 *
 * Usage:
 *   node src/seed/run.js                     # import everything
 *   node src/seed/run.js --csv-only          # only CSV exports
 *   node src/seed/run.js --json-only         # only bundled JSON packs
 *
 * Requires .env with DB_* values and migrations already run.
 */

const fs = require('fs');
const path = require('path');
const { query } = require('../models/db');

let csvParse;
try {
  const csvParseModule = require('csv-parse/sync');
  csvParse = csvParseModule.parse || csvParseModule;
} catch (_) {
  csvParse = null;
}

const ROOT = '/run/media/kisna/AutoData/codes/AndroidProjects/PrayasNow';
const CSV_DIR = path.join(ROOT, 'qt_admin_tool/csv_exports');
const ASSETS_DIR = path.join(ROOT, 'app/src/main/assets');
const CONTENT_PACKS_DIR = path.join(ROOT, 'content_packs');

function parseArgs(argv) {
  const args = { csvOnly: false, jsonOnly: false, csvDir: CSV_DIR, pack: null };
  for (const a of argv) {
    if (a === '--csv-only') args.csvOnly = true;
    if (a === '--json-only') args.jsonOnly = true;
    if (a === '--pyq-only') args.pyqOnly = true;
    if (a.startsWith('--dir=')) args.csvDir = a.slice(6);
    if (a.startsWith('--pack=')) args.pack = a.slice(7);
  }
  return args;
}

function parseCsvManual(text) {
  const lines = text.split(/\r?\n/).filter((l) => l.trim().length > 0);
  if (lines.length === 0) return [];
  const header = lines[0].split(',').map((h) => h.trim());
  const rows = [];
  for (let i = 1; i < lines.length; i++) {
    const vals = lines[i].split(',');
    const row = {};
    for (let j = 0; j < header.length; j++) {
      row[header[j]] = (vals[j] || '').trim();
    }
    rows.push(row);
  }
  return rows;
}

function parseCsv(text) {
  if (csvParse) {
    return csvParse(text, { columns: true, skip_empty_lines: true, trim: true, relax_column_count: true });
  }
  return parseCsvManual(text);
}

function toBool(v) {
  return String(v).toLowerCase() === 'true' || String(v) === '1';
}

function toInt(v, def = 0) {
  const n = parseInt(String(v), 10);
  return Number.isNaN(n) ? def : n;
}

function jsonArrayOrEmpty(v) {
  if (!v || String(v).trim() === '') return '[]';
  try {
    JSON.parse(v);
    return v;
  } catch (_) {
    return JSON.stringify([v]);
  }
}

async function importCsv(csvDir) {
  if (!fs.existsSync(csvDir)) {
    console.log('[seed] CSV dir not found:', csvDir);
    return { exams: 0, tests: 0, questions: 0 };
  }

  const csvFiles = [];
  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (entry.name.endsWith('.csv')) csvFiles.push(full);
    }
  }
  walk(csvDir);

  console.log(`[seed] found ${csvFiles.length} CSV files`);

  let exams = 0, tests = 0, questions = 0;
  const examMap = new Map();
  const testMap = new Map();

  for (const file of csvFiles) {
    const text = fs.readFileSync(file, 'utf8');
    let rows;
    try {
      rows = parseCsv(text);
    } catch (err) {
      console.error(`[seed] failed to parse ${file}:`, err.message);
      continue;
    }

    const rel = path.relative(csvDir, file);
    const parts = rel.split(path.sep);
    const classDir = parts[0] || 'class_6';
    const subjectDir = parts[1] || 'general';
    const chapterFile = parts[parts.length - 1] || 'ch.csv';
    const chapterName = chapterFile.replace(/\.csv$/, '').replace(/^ch_\d+_/, '');

    const examId = `cbse-${classDir}`;
    const examName = `CBSE ${classDir.replace('_', ' ')}`;
    const examCategory = 'SCHOOL';

    if (!examMap.has(examId)) {
      await query(
        `INSERT INTO exams (id, name, short_name, description, category, group_name, icon_name, color, sort_order, is_active, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
         ON DUPLICATE KEY UPDATE updated_at = NOW()`,
        [examId, examName, classDir.replace('_', ' '), `${examName} curriculum`, examCategory, 'CBSE', 'school', '#2E7D32', 0, true]
      );
      examMap.set(examId, true);
      exams++;
    }

    const testId = `${classDir}-${subjectDir}-${chapterName}`.replace(/[^a-z0-9-]/gi, '-').toLowerCase();
    const testTitle = `${chapterName.replace(/_/g, ' ')} — ${subjectDir.charAt(0).toUpperCase() + subjectDir.slice(1)}`;

    if (!testMap.has(testId)) {
      await query(
        `INSERT INTO tests (id, exam_id, title, description, type, duration_minutes, negative_marking_percent, sections, question_count, max_marks, difficulty, is_published, is_active, sort_order, title_hi, description_hi, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
         ON DUPLICATE KEY UPDATE title = VALUES(title), updated_at = NOW()`,
        [testId, examId, testTitle, `Practice questions for ${chapterName}`, 'PRACTICE', 0, 0,
          JSON.stringify([{ id: 's01', name: chapterName, subjectName: subjectDir }]), 0, 0, 'MEDIUM', true, true, 0, '', '']
      );
      testMap.set(testId, true);
      tests++;
    }

    const sectionId = 's01';
    const sectionName = chapterName;
    let batch = [];
    for (const row of rows) {
      const qid = row.id || `${testId}-q${questions + batch.length + 1}`;
      const options = [
        row.option1, row.option2, row.option3, row.option4
      ].filter((o) => o && o.length > 0);
      const correctIndex = toInt(row.correctIndex, 0);
      const text = row.text || '';
      if (!text) continue;

      batch.push([
        qid, testId, examId, sectionId, sectionName, text,
        JSON.stringify(options), correctIndex,
        row.explanation || '', toInt(row.points, 1),
        row.topic || subjectDir, row.difficulty || 'MEDIUM', toInt(row.orderIndex, 1),
        true, row.imageUrl || '', row.textHi || '', jsonArrayOrEmpty(row.optionsHi), row.explanationHi || ''
      ]);
    }

    if (batch.length > 0) {
      for (let i = 0; i < batch.length; i += 100) {
        const chunk = batch.slice(i, i + 100);
        const placeholders = Array(18).fill('?').join(',');
        const values = chunk.map(() => `(${placeholders}, NOW(), NOW())`).join(',');
        const params = chunk.flat();
        await query(
          `INSERT INTO questions (id, test_id, exam_id, section_id, section_name, text, options, correct_option_index, explanation, points, topic, difficulty, order_index, is_active, image_url, text_hi, options_hi, explanation_hi, created_at, updated_at)
           VALUES ${values}
           ON DUPLICATE KEY UPDATE text = VALUES(text), updated_at = NOW()`,
          params
        );
      }
      questions += batch.length;

      await query(
        `UPDATE tests SET question_count = (SELECT COUNT(*) FROM questions WHERE test_id = ? AND is_active = TRUE),
                         max_marks = (SELECT COALESCE(SUM(points),0) FROM questions WHERE test_id = ? AND is_active = TRUE)
         WHERE id = ?`,
        [testId, testId, testId]
      );
    }
  }

  console.log(`[seed] CSV import done: ${exams} exams, ${tests} tests, ${questions} questions`);
  return { exams, tests, questions };
}

async function importJsonPacks(assetsDir) {
  if (!fs.existsSync(assetsDir)) {
    console.log('[seed] assets dir not found:', assetsDir);
    return { exams: 0, tests: 0, questions: 0 };
  }

  const jsonFiles = fs.readdirSync(assetsDir).filter((f) => f.endsWith('.json'));
  console.log(`[seed] found ${jsonFiles.length} JSON pack files`);

  let exams = 0, tests = 0, questions = 0;
  const examMap = new Map();
  const testMap = new Map();

  for (const file of jsonFiles) {
    const full = path.join(assetsDir, file);
    let data;
    try {
      data = JSON.parse(fs.readFileSync(full, 'utf8'));
    } catch (err) {
      console.error(`[seed] failed to parse ${file}:`, err.message);
      continue;
    }

    const packExams = data.exams || [];
    for (const ex of packExams) {
      const examId = ex.id;
      if (!examMap.has(examId)) {
        await query(
          `INSERT INTO exams (id, name, short_name, description, category, group_name, icon_name, color, sort_order, is_active, created_at, updated_at)
           VALUES (?,?,?,?,?,?,?,?,?,?,NOW(),NOW())
           ON DUPLICATE KEY UPDATE
             name = VALUES(name), short_name = VALUES(short_name), description = VALUES(description),
             category = VALUES(category), group_name = VALUES(group_name), icon_name = VALUES(icon_name),
             color = VALUES(color), sort_order = VALUES(sort_order), is_active = VALUES(is_active), updated_at = NOW()`,
          [examId, ex.name, ex.shortName, ex.description, ex.category || 'SCHOOL', ex.groupName,
           ex.iconName || 'quiz', ex.color || '#6366f1', ex.sortOrder || 0, ex.isActive !== false]
        );
        examMap.set(examId, true);
        exams++;
      }

      const packTests = ex.tests || [];
      for (const t of packTests) {
        const testId = t.id;
        if (!testMap.has(testId)) {
          await query(
            `INSERT INTO tests (id, exam_id, title, description, type, duration_minutes, negative_marking_percent, sections, question_count, max_marks, difficulty, is_published, is_active, sort_order, title_hi, description_hi, created_at, updated_at)
             VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,NOW(),NOW())
             ON DUPLICATE KEY UPDATE
               title = VALUES(title), description = VALUES(description), type = VALUES(type),
               duration_minutes = VALUES(duration_minutes), negative_marking_percent = VALUES(negative_marking_percent),
               sections = VALUES(sections), question_count = VALUES(question_count), max_marks = VALUES(max_marks),
               difficulty = VALUES(difficulty), is_published = VALUES(is_published), is_active = VALUES(is_active),
               sort_order = VALUES(sort_order), title_hi = VALUES(title_hi), description_hi = VALUES(description_hi),
               updated_at = NOW()`,
            [testId, examId, t.title, t.description, t.type || 'PRACTICE', t.durationMinutes || 0,
             t.negativeMarkingPercent || 0,
             JSON.stringify(t.sections || [{ id: 's01', name: t.sectionName || 'General', subjectName: '' }]),
             t.questionCount || 0, t.maxMarks || 0, t.difficulty || 'MEDIUM',
             t.isPublished !== false, t.isActive !== false,
             t.sortOrder || 0, t.titleHi || '', t.descriptionHi || '']
          );
          testMap.set(testId, true);
          tests++;
        }

        const packQuestions = t.questions || [];
        // Batch-insert: the PYQ packs hold ~148k questions, and one query per question over a
        // remote MySQL connection is the difference between minutes and hours.
        const rows = packQuestions.map((q, idx) => [
          q.id, testId, examId, q.sectionId || 's01', q.sectionName || '', q.text, JSON.stringify(q.options || []),
          // PYQ pack files use correctIndex; the app's own wire format uses correctOptionIndex.
          q.correctOptionIndex ?? q.correctIndex ?? 0, q.explanation || '', q.points || 1, q.topic || '', q.difficulty || 'MEDIUM',
          q.orderIndex ?? idx + 1, q.isActive !== false, q.imageUrl || '', q.textHi || '',
          JSON.stringify(q.optionsHi || []), q.explanationHi || ''
        ]);
        for (let i = 0; i < rows.length; i += 200) {
          const chunk = rows.slice(i, i + 200);
          const placeholders = Array(18).fill('?').join(',');
          const values = chunk.map(() => `(${placeholders}, NOW(), NOW())`).join(',');
          await query(
            `INSERT INTO questions (id, test_id, exam_id, section_id, section_name, text, options, correct_option_index, explanation, points, topic, difficulty, order_index, is_active, image_url, text_hi, options_hi, explanation_hi, created_at, updated_at)
             VALUES ${values}
             ON DUPLICATE KEY UPDATE
               text = VALUES(text), options = VALUES(options), correct_option_index = VALUES(correct_option_index),
               explanation = VALUES(explanation), points = VALUES(points), topic = VALUES(topic),
               difficulty = VALUES(difficulty), order_index = VALUES(order_index), is_active = VALUES(is_active),
               image_url = VALUES(image_url), text_hi = VALUES(text_hi), options_hi = VALUES(options_hi),
               explanation_hi = VALUES(explanation_hi), updated_at = NOW()`,
            chunk.flat()
          );
          questions += chunk.length;
        }

        await query(
          `UPDATE tests SET question_count = (SELECT COUNT(*) FROM questions WHERE test_id = ? AND is_active = TRUE),
                           max_marks = (SELECT COALESCE(SUM(points),0) FROM questions WHERE test_id = ? AND is_active = TRUE)
          WHERE id = ?`,
          [testId, testId, testId]
        );
      }
    }
  }

  console.log(`[seed] JSON import done: ${exams} exams, ${tests} tests, ${questions} questions`);
  return { exams, tests, questions };
}

// ---------- PYQ content packs (large SSC previous-year files) ----------

async function importContentPacks(packsDir, onlyPack = null) {
  if (!fs.existsSync(packsDir)) {
    console.log('[seed] content_packs dir not found:', packsDir);
    return { exams: 0, tests: 0, questions: 0 };
  }

  const packFiles = fs.readdirSync(packsDir)
    .filter((f) => f.endsWith('.json') && (!onlyPack || f.includes(onlyPack)));
  // eslint-disable-next-line no-console
  console.log(`[seed] found ${packFiles.length} PYQ content pack files`);

  let exams = 0, tests = 0, questions = 0;
  const examMap = new Map();
  const testMap = new Map();

  for (const file of packFiles) {
    const full = path.join(packsDir, file);
    let data;
    try {
      const raw = fs.readFileSync(full, 'utf8');
      data = JSON.parse(raw);
    } catch (err) {
      // eslint-disable-next-line no-console
      console.error(`[seed] failed to parse ${file}:`, err.message);
      continue;
    }

    const packExams = data.exams || [];
    for (const ex of packExams) {
      const examId = ex.id;
      if (!examMap.has(examId)) {
        await query(
          `INSERT INTO exams (id, name, short_name, description, category, group_name, icon_name, color, sort_order, is_active, created_at, updated_at)
           VALUES (?,?,?,?,?,?,?,?,?,?,NOW(),NOW())
           ON DUPLICATE KEY UPDATE
             name = VALUES(name), short_name = VALUES(short_name), description = VALUES(description),
             category = VALUES(category), group_name = VALUES(group_name), icon_name = VALUES(icon_name),
             color = VALUES(color), sort_order = VALUES(sort_order), is_active = VALUES(is_active), updated_at = NOW()`,
          [examId, ex.name, ex.shortName, ex.description, ex.category || 'COMPETITIVE', ex.groupName,
           ex.iconName || 'quiz', ex.color || '#156C4B', ex.sortOrder || 0, ex.isActive !== false]
        );
        examMap.set(examId, true);
        exams++;
      }

      const packTests = ex.tests || [];
      for (const t of packTests) {
        const testId = t.id;
        if (!testMap.has(testId)) {
          await query(
            `INSERT INTO tests (id, exam_id, title, description, type, duration_minutes, negative_marking_percent, sections, question_count, max_marks, difficulty, is_published, is_active, sort_order, title_hi, description_hi, created_at, updated_at)
             VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,NOW(),NOW())
             ON DUPLICATE KEY UPDATE
               title = VALUES(title), description = VALUES(description), type = VALUES(type),
               duration_minutes = VALUES(duration_minutes), negative_marking_percent = VALUES(negative_marking_percent),
               sections = VALUES(sections), question_count = VALUES(question_count), max_marks = VALUES(max_marks),
               difficulty = VALUES(difficulty), is_published = VALUES(is_published), is_active = VALUES(is_active),
               sort_order = VALUES(sort_order), title_hi = VALUES(title_hi), description_hi = VALUES(description_hi),
               updated_at = NOW()`,
            [testId, examId, t.title, t.description, t.type || 'PREVIOUS_YEAR', t.durationMinutes || 60,
             t.negativeMarkingPercent || 0,
             JSON.stringify(t.sections || [{ id: 's01', name: t.sectionName || 'General', subjectName: '' }]),
             t.questionCount || 0, t.maxMarks || 0, t.difficulty || 'MEDIUM',
             t.isPublished !== false, t.isActive !== false,
             t.sortOrder || 0, t.titleHi || '', t.descriptionHi || '']
          );
          testMap.set(testId, true);
          tests++;
        }

        const packQuestions = t.questions || [];
        // Batch-insert: the PYQ packs hold ~148k questions, and one query per question over a
        // remote MySQL connection is the difference between minutes and hours.
        const rows = packQuestions.map((q, idx) => [
          q.id, testId, examId, q.sectionId || 's01', q.sectionName || '', q.text, JSON.stringify(q.options || []),
          // PYQ pack files use correctIndex; the app's own wire format uses correctOptionIndex.
          q.correctOptionIndex ?? q.correctIndex ?? 0, q.explanation || '', q.points || 1, q.topic || '', q.difficulty || 'MEDIUM',
          q.orderIndex ?? idx + 1, q.isActive !== false, q.imageUrl || '', q.textHi || '',
          JSON.stringify(q.optionsHi || []), q.explanationHi || ''
        ]);
        for (let i = 0; i < rows.length; i += 200) {
          const chunk = rows.slice(i, i + 200);
          const placeholders = Array(18).fill('?').join(',');
          const values = chunk.map(() => `(${placeholders}, NOW(), NOW())`).join(',');
          await query(
            `INSERT INTO questions (id, test_id, exam_id, section_id, section_name, text, options, correct_option_index, explanation, points, topic, difficulty, order_index, is_active, image_url, text_hi, options_hi, explanation_hi, created_at, updated_at)
             VALUES ${values}
             ON DUPLICATE KEY UPDATE
               text = VALUES(text), options = VALUES(options), correct_option_index = VALUES(correct_option_index),
               explanation = VALUES(explanation), points = VALUES(points), topic = VALUES(topic),
               difficulty = VALUES(difficulty), order_index = VALUES(order_index), is_active = VALUES(is_active),
               image_url = VALUES(image_url), text_hi = VALUES(text_hi), options_hi = VALUES(options_hi),
               explanation_hi = VALUES(explanation_hi), updated_at = NOW()`,
            chunk.flat()
          );
          questions += chunk.length;
        }

        await query(
          `UPDATE tests SET question_count = (SELECT COUNT(*) FROM questions WHERE test_id = ? AND is_active = TRUE),
                           max_marks = (SELECT COALESCE(SUM(points),0) FROM questions WHERE test_id = ? AND is_active = TRUE)
          WHERE id = ?`,
          [testId, testId, testId]
        );
      }
    }
  }

  // eslint-disable-next-line no-console
  console.log(`[seed] PYQ import done: ${exams} exams, ${tests} tests, ${questions} questions`);
  return { exams, tests, questions };
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  console.log('[seed] starting content migration');

  let result = { exams: 0, tests: 0, questions: 0 };
  if (!args.jsonOnly && !args.pyqOnly) {
    const r1 = await importCsv(args.csvDir);
    result.exams += r1.exams; result.tests += r1.tests; result.questions += r1.questions;
  }
  if (!args.csvOnly && !args.pyqOnly) {
    const r2 = await importJsonPacks(ASSETS_DIR);
    result.exams += r2.exams; result.tests += r2.tests; result.questions += r2.questions;
  }
  const r3 = await importContentPacks(CONTENT_PACKS_DIR, args.pack);
  result.exams += r3.exams; result.tests += r3.tests; result.questions += r3.questions;

  console.log(`[seed] migration complete: ${result.exams} exams, ${result.tests} tests, ${result.questions} questions`);
  process.exit(0);
}

main().catch((err) => {
  console.error('[seed] fatal:', err);
  process.exit(1);
});
