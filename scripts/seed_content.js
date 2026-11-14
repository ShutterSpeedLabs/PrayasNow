#!/usr/bin/env node
/**
 * Publishes content packs to Firestore in exactly the wire format the app writes, so
 * seeding from a service account and publishing from the admin panel cannot drift apart.
 *
 * Usage:
 *   npm install firebase-admin
 *   node scripts/seed_content.js /path/to/serviceAccountKey.json
 *   node scripts/seed_content.js key.json --pack path/to/other_pack.json
 *
 * With no --pack arguments it publishes the packs bundled in app/src/main/assets, which
 * is what a fresh install seeds itself from.
 *
 * Set ADMIN_UID=<firebase uid> to also create admins/{uid}. That document is what unlocks
 * the admin panel, and Firestore rules deny all client writes to it.
 *
 * Document ids come from the pack, so re-running overwrites the same documents. Users,
 * sessions, attempts and bookmarks are never touched.
 */
const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
const credentialPath = args.find((arg) => !arg.startsWith('--'));
if (!credentialPath) {
  console.error('Usage: node scripts/seed_content.js <serviceAccountKey.json> [--pack file]');
  process.exit(1);
}

const packFlags = [];
args.forEach((arg, index) => {
  if (arg === '--pack') packFlags.push(args[index + 1]);
});
if (packFlags.some((file) => !file)) {
  console.error('--pack needs a file path.');
  process.exit(1);
}

const admin = require('firebase-admin');
admin.initializeApp({ credential: admin.credential.cert(require(path.resolve(credentialPath))) });

const db = admin.firestore();
const BATCH_LIMIT = 400;

const defaultPacks = [
  '../app/src/main/assets/sample_content_school.json',
  '../app/src/main/assets/sample_content_competitive.json',
  '../app/src/main/assets/current_affairs_2026.json',
].map((relative) => path.join(__dirname, relative));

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

async function commitInBatches(writes) {
  for (let offset = 0; offset < writes.length; offset += BATCH_LIMIT) {
    const batch = db.batch();
    writes.slice(offset, offset + BATCH_LIMIT).forEach((write) => batch.set(write.ref, write.data));
    await batch.commit();
  }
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

  const writes = [
    ...exams.map((exam) => ({ ref: db.collection('exams').doc(exam.id), data: exam })),
    ...tests.map((test) => ({ ref: db.collection('tests').doc(test.id), data: test })),
    ...questions.map((question) => ({
      ref: db.collection('questions').doc(question.id),
      data: question,
    })),
  ];
  await commitInBatches(writes);

  const adminUid = process.env.ADMIN_UID;
  if (adminUid) {
    await db.collection('admins').doc(adminUid).set({ createdAt: Date.now(), source: 'seed' });
  }

  console.log(`Published ${exams.length} exams, ${tests.length} tests and ${questions.length} questions.`);
  if (adminUid) console.log(`Granted admin access to ${adminUid}.`);
}

seed().catch((error) => {
  console.error('Seeding failed:', error.message);
  process.exitCode = 1;
});
