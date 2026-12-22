#!/usr/bin/env node
/**
 * Merges the hand-authored Class 6 subject files into one publishable pack.
 *
 * The questions are authored by hand, one file per subject, so a subject can be reviewed and
 * fixed without touching the others. This script only assembles them: it adds the exam wrapper,
 * fills the defaults the app's parser supplies anyway, and refuses to emit a pack that the
 * app would reject.
 *
 * Usage:
 *   node tools/merge_class_pack.js --class 6 --out content_packs/class6.json
 *
 * Each source file is `content_packs/class6-src/<subject>.json` and holds:
 *   { "subject": "Mathematics", "tests": [ { "title": ..., "questions": [...] } ] }
 */
const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
function flag(name, fallback = null) {
  const i = args.indexOf(name);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
}

const classNumber = flag('--class', '6');
const outFile = path.resolve(flag('--out', `content_packs/class${classNumber}.json`));
const srcDir = path.resolve(`content_packs/class${classNumber}-src`);

if (!fs.existsSync(srcDir)) {
  console.error(`no source directory ${srcDir}`);
  process.exit(1);
}

const files = fs.readdirSync(srcDir).filter((f) => f.endsWith('.json')).sort();
if (files.length === 0) {
  console.error(`${srcDir} has no .json subject files`);
  process.exit(1);
}

const EXAM_ID = `cbse-class_${classNumber}`;
const examName = `CBSE Class ${classNumber}`;

const tests = [];
const seenTestIds = new Set();
const seenQuestionIds = new Set();
const errors = [];

for (const file of files) {
  const raw = JSON.parse(fs.readFileSync(path.join(srcDir, file), 'utf8'));
  const subject = raw.subject || path.basename(file, '.json');
  if (!Array.isArray(raw.tests) || raw.tests.length === 0) {
    errors.push(`${file}: expected a non-empty "tests" array`);
    continue;
  }

  raw.tests.forEach((test, testIndex) => {
    const testId = test.id || `${EXAM_ID}-${subject.toLowerCase().replace(/\s+/g, '-')}-t${testIndex + 1}`;
    if (seenTestIds.has(testId)) errors.push(`${file}: duplicate test id ${testId}`);
    seenTestIds.add(testId);

    const questions = (test.questions || []).map((q, qi) => {
      const id = q.id || `${testId}-q${qi + 1}`;
      if (seenQuestionIds.has(id)) errors.push(`${file}: duplicate question id ${id}`);
      seenQuestionIds.add(id);
      if (!Array.isArray(q.options) || q.options.length < 2) {
        errors.push(`${file}: ${id} needs 2+ options`);
      }
      const correctIndex = q.correctIndex ?? (q.options || []).indexOf(q.correctAnswer);
      if (!(correctIndex >= 0 && correctIndex < (q.options || []).length)) {
        errors.push(`${file}: ${id} correctIndex does not point at an option`);
      }
      return {
        id,
        text: q.text,
        options: q.options,
        correctIndex,
        explanation: q.explanation || '',
        topic: q.topic || subject,
        difficulty: q.difficulty || 'MEDIUM',
      };
    });

    if (questions.length === 0) errors.push(`${file}: ${testId} has no questions`);

    tests.push({
      id: testId,
      examId: EXAM_ID,
      title: test.title || `${examName} ${subject}`,
      description: test.description || '',
      type: test.type || 'PRACTICE',
      durationMinutes: test.durationMinutes ?? 0,
      negativeMarkingPercent: test.negativeMarkingPercent ?? 0,
      difficulty: test.difficulty || 'MEDIUM',
      isPublished: true,
      isActive: true,
      sortOrder: tests.length,
      sections: (test.sections && test.sections.length)
        ? test.sections
        : [{ id: `${testId}-s1`, name: test.sectionName || subject, subjectName: subject }],
      questions,
    });
  });
}

if (errors.length) {
  console.error('refusing to write; fix these first:');
  for (const e of errors.slice(0, 20)) console.error('  -', e);
  process.exit(1);
}

const questionTotal = tests.reduce((sum, t) => sum + t.questions.length, 0);
const pack = {
  exams: [
    {
      id: EXAM_ID,
      name: examName,
      shortName: examName,
      description: `${examName} practice tests across all subjects, authored for offline practice.`,
      category: 'SCHOOL',
      groupName: 'School',
      iconName: 'school',
      color: '#156C4B',
      sortOrder: 0,
      isActive: true,
      tests,
    },
  ],
};

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, JSON.stringify(pack, null, 1));
console.log(
  `wrote ${path.relative(process.cwd(), outFile)}: ${tests.length} tests, ${questionTotal} questions`
);