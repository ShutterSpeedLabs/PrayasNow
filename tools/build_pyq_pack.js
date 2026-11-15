#!/usr/bin/env node
/**
 * Builds a PrayasNow content pack from the public SSC previous-year-question corpus.
 *
 * Input : one paper JSON per file, as published in
 *         pritammaity7/repeatermock-pyq-papers (SSC-CGL/CHSL/MTS/GD/CPO/...).
 * Output: a single pack in the exact shape parseContentPack() and seed_content.js accept,
 *         so the same file can be validated by the app, the JVM tests and this script.
 *
 * Why a converter rather than a direct publish: the source schema (options as
 * {label,text}, `correct` as a label string) is not the app's (options as string[],
 * `correctOptionIndex` as an int). Getting that mapping wrong at 140k questions would be
 * expensive to discover, so the mapping is written once, validated, and unit-tested.
 *
 * Usage:
 *   node tools/build_pyq_pack.js --out pack.json [--limit N] [--exam SSC-CGL] [--year 2025]
 *
 * No network access and no dependencies: the paper files are read from a local checkout.
 */

const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
function flag(name, fallback = null) {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
}

const outFile = flag('out');
const sourceRoot = flag('source') || 'pyq-papers';
const limit = Number(flag('limit', '0')) || 0;
const maxPapers = Number(flag('papers', '0')) || 0;
const onlyExam = flag('exam');
const onlyYear = flag('year');
const spanYears = (flag('years') || '').split(',').map((s) => s.trim()).filter(Boolean);
// Papers before this are excluded unless --min-year is given. The corpus starts at 2016 and
// the older papers are a small share of the total; dropping them keeps the browse focused on
// exams a student would still be asked about.
const minYear = Number(flag('min-year', '2019'));

if (!outFile) {
  console.error('Usage: node tools/build_pyq_pack.js --out pack.json [--limit N] [--exam SSC-CGL] [--year 2025]');
  process.exit(1);
}
if (!fs.existsSync(sourceRoot)) {
  console.error(`Source checkout not found at ${sourceRoot}. Pass --source <dir> with the paper JSONs.`);
  process.exit(1);
}

const EXAM_NAMES = {
  'SSC-CGL': 'SSC CGL',
  'SSC-CHSL': 'SSC CHSL',
  'SSC-MTS': 'SSC MTS',
  'SSC-GD': 'SSC GD Constable',
  'SSC-CPO': 'SSC CPO',
  'SSC-Selection-Post': 'SSC Selection Post',
  'SSC-Stenographer': 'SSC Stenographer',
};

/** Recursively collects paper JSON files, mirroring the corpus layout. */
function collect(dir, acc = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) collect(full, acc);
    else if (entry.name.endsWith('.json') && !entry.name.startsWith('index')) acc.push(full);
  }
  return acc;
}

/** Reads a paper once to get its year, with a cache so the scan does not re-read. */
const yearCache = new Map();
function yearOfPaper(file) {
    if (!yearCache.has(file)) {
        try {
            yearCache.set(file, yearOf(file, JSON.parse(fs.readFileSync(file, 'utf8'))));
        } catch (e) {
            yearCache.set(file, 0);
        }
    }
    return yearCache.get(file);
}

/**
 * The paper year, by the corpus's own rule: the first 20xx in the deepest folder segment
 * that has one, else the first 20xx in the title. Getting this wrong would file a paper
 * under the wrong year, which is the one thing a PYQ browse must get right.
 */
function yearOf(filePath, doc) {
  const segments = path.dirname(filePath).split(path.sep);
  for (let i = segments.length - 1; i >= 0; i--) {
    const m = segments[i].match(/(20\d{2})/);
    if (m) return Number(m[1]);
  }
  const m = String(doc.title || '').match(/(20\d{2})/);
  return m ? Number(m[1]) : 0;
}

/**
 * One paper -> one test, one question -> one question row.
 *
 * The correct answer is resolved by option *label*, not position: the source stores
 * `correct: "3"` and options out of order, so index lookup would silently mark the wrong
 * option. Returns null when the paper has no usable questions, which is a skip rather than
 * an error, because the corpus contains a few papers with no parseable options.
 */
function convertPaper(filePath, examId) {
  let doc;
  try {
    doc = JSON.parse(fs.readFileSync(filePath, 'utf8'));
  } catch (e) {
    return { skipped: `unreadable JSON: ${path.basename(filePath)}` };
  }

  const sourceQuestions = Array.isArray(doc.questions) ? doc.questions : [];
  if (sourceQuestions.length === 0) return { skipped: `no questions: ${path.basename(filePath)}` };

  const year = yearOf(filePath, doc);
  const title = String(doc.title || path.basename(filePath, '.json')).trim();
  const slug = path.basename(filePath, '.json').replace(/[^A-Za-z0-9]/g, '-').slice(-40);
  const testId = `pyq-${examId.toLowerCase()}-${year}-${slug}`.toLowerCase();

  const questions = [];
  const sections = [];

  sourceQuestions.forEach((q, index) => {
    const options = (q.options || []).map((o) => String((o && o.text) || o || '').trim());
    if (options.length < 2 || options.some((o) => !o)) return;

    // The app requires every option to be distinct, and a source paper occasionally repeats
    // one (a distractor identical to the key). Dropping the question is the honest fix: two
    // identical options cannot both be shown with one marked correct.
    const distinct = options.map((o) => o.toLowerCase());
    if (new Set(distinct).size !== distinct.length) {
      return { skipped: `duplicate options: ${path.basename(filePath)} q${index + 1}` };
    }

    const labels = (q.options || []).map((o) => String((o && o.label) || '').trim());
    const correctLabel = String(q.correct || '').trim();
    let correctIndex = labels.indexOf(correctLabel);
    // Some papers store the correct answer as an option index string ("0".."3"); accept it
    // only when it is not also a valid label, so a real label always wins.
    if (correctIndex < 0 && /^\d+$/.test(correctLabel)) {
      const asIndex = Number(correctLabel);
      if (asIndex >= 0 && asIndex < options.length) correctIndex = asIndex;
    }
    if (correctIndex < 0) return;

    // `concept` is the closest thing the source has to a topic; `tags` carries the section
    // hint. Both are display-only here, which is all the app uses them for.
    const topic = String(q.concept || (Array.isArray(q.tags) ? q.tags[0] : '') || 'General').trim();
    const sectionName = String(q.section || 'General').trim();

    questions.push({
      id: `${testId}-q${String(index + 1).padStart(3, '0')}`,
      text: String(q.question || '').trim(),
      options,
      correctIndex,
      explanation: String(q.solution || '').trim(),
      topic,
      difficulty: 'MEDIUM',
      sectionId: `${testId}-s1`,
      sectionName,
      reference: {
        sourceType: 'PREVIOUS_YEAR',
        source: 'SSC',
        detail: doc.title || '',
        year,
        date: '',
      },
      // The corpus carries no images for these papers; leave the field empty rather than
      // pointing at a missing asset.
      imageUrl: '',
      latexFormula: '',
      formulaDisplay: '',
    });
    if (!sections.length) sections.push({ id: `${testId}-s1`, name: sectionName });
  });

  if (questions.length === 0) return { skipped: `no valid questions: ${path.basename(filePath)}` };

  return {
    test: {
      id: testId,
      // examId is required by the app's parser and by ContentRepository's per-exam queries.
      examId,
      title,
      description: `${title}. Official paper, reproduced for practice.`,
      type: 'PREVIOUS_YEAR',
      durationMinutes: 60,
      negativeMarkingPercent: 33,
      sections,
      sectionName: sections[0].name,
      // Aggregates the app reads on the test detail and catalogue screens. seed_content.js
      // recomputes them, but a pack must stand alone, so they are set here.
      questionCount: questions.length,
      maxMarks: questions.reduce((sum, q) => sum + (q.points || 1), 0),
      difficulty: 'MEDIUM',
      isPublished: true,
      isActive: true,
      sortOrder: 0,
      questions,
    },
  };
}

// ---------------------------------------------------------------- main

const examDirs = fs.readdirSync(sourceRoot, { withFileTypes: true })
  .filter((e) => e.isDirectory() && e.name.startsWith('SSC-'))
  .map((e) => e.name)
  .filter((name) => !onlyExam || name === onlyExam);

const exams = [];

const questions = [];
const skipped = [];
let read = 0;

for (const examKey of examDirs) {
  const examId = examKey.toLowerCase();
  const examName = EXAM_NAMES[examKey] || examKey;
  const files = collect(path.join(sourceRoot, examKey));

    // `--papers N` picks the first N files, which for one year is still one year. `--years`
    // takes one paper per listed year instead, so a small sample can still exercise the
    // year parsing across a span.
    let forExam = files.filter((file) => !onlyYear || String(yearOfPaper(file)) === String(onlyYear));
    // Drop papers older than --min-year. The corpus contains 2016-2018 papers that are
    // still in the pattern's history but not what a current aspirant needs to browse.
    if (minYear) forExam = forExam.filter((file) => yearOfPaper(file) >= minYear);
    if (spanYears.length) {
        forExam = spanYears
            .map((year) => files.find((file) => String(yearOfPaper(file)) === String(year)))
            .filter(Boolean);
    }
    if (maxPapers) forExam = forExam.slice(0, maxPapers);

  if (forExam.length === 0) continue;

  let testCount = 0;
  const examTests = [];
  for (const file of forExam) {
    if (maxPapers && examTests.length >= maxPapers) break;
    const result = convertPaper(file, examId);
    if (result.skipped) { skipped.push(result.skipped); continue; }
    // The test's questions are nested inside it, and the flat list is kept for counting.
    examTests.push(result.test);
    questions.push(...result.test.questions.map((q) => ({ ...q, testId: result.test.id, examId })));
    testCount++;
    if (limit && read >= limit) break;
  }

  if (testCount > 0) {
    exams.push({
      id: examId,
      name: examName,
      shortName: examName.replace('SSC ', ''),
      description: `${examName} previous-year papers, reproduced for offline practice.`,
      category: 'COMPETITIVE',
      groupName: 'SSC',
      iconName: 'quiz',
      color: '#156C4B',
      sortOrder: exams.length,
      isActive: true,
      // Tests are nested inside their exam: that is the pack shape parseContentPack and
      // seed_content.js both expect, and getting it wrong makes the whole exam fail to parse.
      tests: examTests,
    });
  }
}

const pack = { exams };
fs.writeFileSync(outFile, JSON.stringify(pack, null, 1));

// A split-per-exam output for publishing: each file is one exam, so an import can be
// resumed per exam and a failure does not mean re-reading 280 MB.
if (flag('split')) {
    const splitDir = flag('split');
    fs.mkdirSync(splitDir, { recursive: true });
    for (const exam of exams) {
        const file = path.join(splitDir, `${exam.id}.json`);
        fs.writeFileSync(file, JSON.stringify({ exams: [exam] }, null, 1));
        const size = (fs.statSync(file).size / 1048576).toFixed(1);
        const q = exam.tests.reduce((n, t) => n + t.questions.length, 0);
        console.log(`split: ${path.basename(file)}  ${exam.tests.length} tests, ${q} questions, ${size} MB`);
    }
}

const counts = questions.reduce((acc, q) => {
  acc[q.topic] = (acc[q.topic] || 0) + 1;
  return acc;
}, {});
const topTopics = Object.entries(counts).sort((a, b) => b[1] - a[1]).slice(0, 10);

const testCount = exams.reduce((n, e) => n + (e.tests ? e.tests.length : 0), 0);
console.log(`exams:    ${exams.length}`);
console.log(`tests:    ${testCount}`);
console.log(`questions:${questions.length}`);
console.log(`skipped:  ${skipped.length}`);
if (topTopics.length) {
  console.log('top topics:');
  topTopics.forEach(([topic, n]) => console.log(`  ${topic}: ${n}`));
}
if (skipped.length) {
  console.log('first skips:');
  skipped.slice(0, 5).forEach((s) => console.log(`  ${s}`));
}