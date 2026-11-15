#!/usr/bin/env node
/**
 * Publishes content packs to Firestore in exactly the wire format the app writes, so
 * seeding from a service account and publishing from the admin panel cannot drift apart.
 *
 * Usage:
 *   # Uses the Firebase CLI login (recommended: no key to download or protect)
 *   node scripts/seed_content.js --pack content_packs/ssc-cgl.json
 *
 *   # Or with an explicit service-account key, for CI or a machine with no CLI login
 *   node scripts/seed_content.js /path/to/serviceAccountKey.json --pack path/to/other_pack.json
 *
 * With no --pack arguments it publishes the packs bundled in app/src/main/assets, which
 * is what a fresh install seeds itself from.
 *
 * --project <id> overrides the project; otherwise .firebaserc's default is used.
 * --resume skips the writes a previous run already committed, using logs/progress.json.
 *
 * Set ADMIN_UID=<firebase uid> to also create admins/{uid}. That document is what unlocks
 * the admin panel, and Firestore rules deny all client writes to it.
 *
 * Document ids come from the pack, so re-running overwrites the same documents. Users,
 * sessions, attempts and bookmarks are never touched.
 */
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const args = process.argv.slice(2);

// Positional arguments are values for their flag, so `--pack file.json` must not mistake
// file.json for a credential path.
const positional = [];
const packFlags = [];
const projectFlags = [];
const progressFlags = [];
const flags = new Set();
for (let index = 0; index < args.length; index += 1) {
  const arg = args[index];
  if (arg === '--pack') packFlags.push(args[(index += 1)]);
  else if (arg === '--project') projectFlags.push(args[(index += 1)]);
  else if (arg === '--progress') progressFlags.push(args[(index += 1)]);
  else if (arg === '--resume' || arg === '--dry-run') flags.add(arg.slice(2));
  else positional.push(arg);
}
if (
  packFlags.some((file) => !file) ||
  projectFlags.some((project) => !project) ||
  progressFlags.some((file) => !file)
) {
  console.error('--pack, --project and --progress need a value.');
  process.exit(1);
}
const credentialPath = positional[0];

// Imported only when a service-account key is supplied: the CLI-login path needs no key and
// must not fail because firebase-admin is installed under functions/ rather than at the root.
const BATCH_LIMIT = 400;

let backend;
if (credentialPath) {
  // Imported here, not at the top: the CLI-login path needs no key and must not fail because
  // firebase-admin lives under functions/node_modules rather than at the repository root.
  const admin = require('firebase-admin');
  admin.initializeApp({ credential: admin.credential.cert(require(path.resolve(credentialPath))) });
  const db = admin.firestore();
  backend = {
    name: 'service account',
    async putAll(writes, { batchSize = BATCH_LIMIT, onBatch } = {}) {
      for (let offset = 0; offset < writes.length; offset += batchSize) {
        const batch = db.batch();
        writes
          .slice(offset, offset + batchSize)
          .forEach(({ collection, id, data }) => batch.set(db.collection(collection).doc(id), data));
        await batch.commit();
        if (onBatch) await onBatch(Math.min(offset + batchSize, writes.length));
      }
    },
  };
} else {
  const { fromCliLogin } = require('./lib/firestore_rest');
  backend = fromCliLogin({
    projectId: projectFlags[0],
    projectRoot: path.join(__dirname, '..'),
  });
  // Not a spread: the backend's methods live on its prototype, and spreading an instance
  // would drop them.
  backend.name = 'firebase CLI login';
}

const defaultPacks = [
  '../app/src/main/assets/sample_content_school.json',
  '../app/src/main/assets/sample_content_competitive.json',
  '../app/src/main/assets/current_affairs_2026.json',
].map((relative) => path.join(__dirname, relative));

/**
 * Identifies the exact sequence of documents a run will write.
 *
 * The saved offset is only trustworthy if the pack is unchanged: a rebuilt pack with the
 * same document count but different ids would make a stale offset skip the wrong writes,
 * which is the one failure that silently loses content rather than duplicating it.
 */
function fingerprintOf(writes) {
  const hash = crypto.createHash('sha1');
  for (const write of writes) hash.update(`${write.collection}/${write.id}\n`);
  return hash.digest('hex');
}

function readProgress(file) {
  if (!fs.existsSync(file)) return {};
  const parsed = JSON.parse(fs.readFileSync(file, 'utf8'));
  return parsed && typeof parsed === 'object' ? parsed : {};
}

function writeProgress(file, progress) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, `${JSON.stringify(progress, null, 2)}\n`);
}

function readPack(file) {
  const raw = JSON.parse(fs.readFileSync(file, 'utf8'));
  if (!Array.isArray(raw.exams) || raw.exams.length === 0) {
    throw new Error(`${file}: expected a non-empty "exams" array`);
  }
  return raw;
}

/** Mirrors ContentPack's parser defaults so a hand-written pack loads the same here and on-device. */
function flatten(pack) {
  const exams = [];
  const tests = [];
  const questions = [];

  (pack.exams || []).forEach((exam, examIndex) => {
    const examId = exam.id || `exam-${examIndex + 1}`;
    const name = (exam.name || '').trim();
    if (!name) throw new Error(`exams[${examIndex}]: name is required`);

    exams.push({
      id: examId,
      name,
      shortName: exam.shortName || name.slice(0, 18),
      description: exam.description || '',
      category: exam.category || 'COMPETITIVE',
      groupName: exam.groupName || '',
      iconName: exam.iconName || 'quiz',
      color: exam.color || '#156C4B',
      sortOrder: exam.sortOrder ?? examIndex,
      isActive: exam.isActive ?? true,
      updatedAtMs: Date.now(),
    });

    (exam.tests || []).forEach((test, testIndex) => {
      const testId = test.id || `${examId}-test-${testIndex + 1}`;
      if (!test.title) throw new Error(`${testId}: title is required`);

      const sections = (test.sections && test.sections.length)
        ? test.sections.map((section, index) => ({
            id: section.id || `${testId}-s${index + 1}`,
            name: section.name || `Section ${index + 1}`,
            subjectName: section.subjectName || '',
          }))
        : [{ id: `${testId}-s1`, name: test.sectionName || 'General', subjectName: '' }];

      const testQuestions = (test.questions || []).map((question, index) => {
        const options = (question.options || []).map((option) => (option || '').trim());
        const correctIndex = question.correctIndex ?? options.indexOf(question.correctAnswer);
        if (options.length < 2) throw new Error(`${testId} q${index + 1}: needs 2+ options`);
        if (correctIndex < 0 || correctIndex >= options.length) {
          throw new Error(`${testId} q${index + 1}: correct answer must point at an option`);
        }
        const section = sections[(question.sectionIndex ?? 0) % sections.length];
        return {
          id: question.id || `${testId}-q${index + 1}`,
          testId,
          examId,
          sectionId: section.id,
          sectionName: section.name,
          text: question.text.trim(),
          options,
          correctOptionIndex: correctIndex,
          explanation: question.explanation || '',
          points: question.points ?? 1,
          topic: question.topic || 'General',
          difficulty: question.difficulty || 'MEDIUM',
          orderIndex: question.orderIndex ?? index,
          isActive: question.isActive ?? true,
          textHi: question.textHi || '',
          optionsHi: question.optionsHi || [],
          explanationHi: question.explanationHi || '',
          reference: question.reference || {},
          imageUrl: question.imageUrl || '',
          latexFormula: question.latexFormula || '',
          formulaDisplay: question.formulaDisplay || '',
          updatedAtMs: Date.now(),
        };
      });
      if (testQuestions.length === 0) throw new Error(`${testId}: at least one question is required`);

      tests.push({
        id: testId,
        examId,
        title: test.title,
        description: test.description || '',
        type: test.type || 'PRACTICE',
        durationMinutes: test.durationMinutes ?? 0,
        negativeMarkingPercent: test.negativeMarkingPercent ?? 0,
        sections,
        questionCount: testQuestions.length,
        maxMarks: testQuestions.reduce((sum, q) => sum + q.points, 0),
        difficulty: test.difficulty || 'MEDIUM',
        isPublished: test.isPublished ?? true,
        isActive: test.isActive ?? true,
        sortOrder: test.sortOrder ?? testIndex,
        titleHi: test.titleHi || '',
        descriptionHi: test.descriptionHi || '',
        updatedAtMs: Date.now(),
      });
      questions.push(...testQuestions);
    });
  });

  return { exams, tests, questions };
}

async function seed() {
  const files = packFlags.length ? packFlags.map((file) => path.resolve(file)) : defaultPacks;
  const packs = files.map((file) => {
    console.log(`Reading ${path.relative(process.cwd(), file)}`);
    return flatten(readPack(file));
  });

  const exams = packs.flatMap((pack) => pack.exams);
  const tests = packs.flatMap((pack) => pack.tests);
  const questions = packs.flatMap((pack) => pack.questions);

  // Order matters. Tests go last: if the quota cuts the run off, the exam is left with no
  // tests rather than with tests whose questions are missing. An exam with no tests is a
  // visible "nothing here yet"; a test that promises 107 questions and delivers 40 is worse.
  const writes = [
    ...exams.map((exam) => ({ collection: 'exams', id: exam.id, data: exam })),
    ...questions.map((question) => ({
      collection: 'questions',
      id: question.id,
      data: question,
    })),
    ...tests.map((test) => ({ collection: 'tests', id: test.id, data: test })),
  ];

  console.log(`Publishing to ${backend.projectId || 'the default project'} via ${backend.name}`);

  if (writes.length > 20_000) {
    console.warn(
      `! ${writes.length} writes exceeds Firestore's 20,000/day free quota. ` +
        'The run will stop partway; re-run with --resume and progress is kept.'
    );
  }

  // Progress is tracked locally, not by asking Firestore what exists: one read per document
  // would spend the read quota (50k/day on Spark, smaller than the write quota) on work that
  // a 200-byte file can remember for free.
  const progressFile = path.resolve(progressFlags[0] || path.join('logs', 'progress.json'));
  const progress = readProgress(progressFile);
  const key = path.relative(process.cwd(), files.length === 1 ? files[0] : 'multiple-packs');
  const fingerprint = fingerprintOf(writes);
  const record = flags.has('resume') ? progress[key] : undefined;
  // A changed pack means the old offset points somewhere else, so it is discarded rather
  // than trusted: skipping writes is the one mistake that silently loses content.
  const skip = record && record.fingerprint === fingerprint ? record.count : 0;
  if (record && record.fingerprint !== fingerprint) {
    console.log('  pack changed since the last run; ignoring the saved offset');
  } else if (skip > 0) {
    console.log(`  resuming: ${skip} documents already written, ${writes.length - skip} to go`);
  }

  const remaining = writes.slice(skip);
  if (flags.has('dry-run')) {
    console.log(
      `Dry run: ${remaining.length} documents to write of ${writes.length} ` +
        `(${exams.length} exams, ${questions.length} questions, ${tests.length} tests).`
    );
    return;
  }
  if (remaining.length === 0) {
    console.log('  already complete');
    return;
  }

  const saveProgress = (count) => {
    progress[key] = { fingerprint, count: skip + count };
    writeProgress(progressFile, progress);
  };

  await backend.putAll(remaining, {
    onBatch: (count) => saveProgress(count),
  });

  const adminUid = process.env.ADMIN_UID;
  if (adminUid) {
    await backend.putAll([
      { collection: 'admins', id: adminUid, data: { createdAt: Date.now(), source: 'seed' } },
    ]);
  }

  console.log(
    `Published ${exams.length} exams, ${questions.length} questions and ${tests.length} tests.`
  );
  if (adminUid) console.log(`Granted admin access to ${adminUid}.`);
}

seed().catch((error) => {
  console.error('Seeding failed:', error.message);
  process.exitCode = 1;
});
