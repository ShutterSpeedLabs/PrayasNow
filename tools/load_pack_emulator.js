#!/usr/bin/env node
/**
 * Loads a content pack into the running Firestore emulator using the Admin SDK.
 *
 * The Admin SDK bypasses security rules, which is what makes this usable without an auth
 * token. That is exactly why it must only ever point at an emulator: the same code against a
 * live project would write regardless of the rules.
 *
 * Usage:
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 \
 *   node tools/load_pack_emulator.js pack.json --project prayasnow-app-c8a0b
 */
const path = require('path');

const args = process.argv.slice(2);
const file = args.find((a) => !a.startsWith('--'));
const project = (() => {
  const i = args.indexOf('--project');
  return i >= 0 ? args[i + 1] : 'prayasnow-app-c8a0b';
})();

if (!file) {
  console.error('Usage: FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node tools/load_pack_emulator.js <pack.json>');
  process.exit(1);
}

// Prefer the functions workspace, which has firebase-admin installed.
let admin;
try {
  admin = require(path.join(__dirname, '..', 'functions', 'node_modules', 'firebase-admin'));
} catch (e) {
  admin = require('firebase-admin');
}

admin.initializeApp({ projectId: project });
const db = admin.firestore();

const BATCH = 400;

async function commit(ops) {
  for (let i = 0; i < ops.length; i += BATCH) {
    const batch = db.batch();
    ops.slice(i, i + BATCH).forEach((op) => {
      const ref = db.collection(op.collection).doc(op.id);
      if (op.delete) batch.delete(ref);
      else batch.set(ref, op.data);
    });
    await batch.commit();
  }
}

async function main() {
  const pack = JSON.parse(require('fs').readFileSync(file, 'utf8'));
  const exams = pack.exams || [];
  const ops = [];
  let qCount = 0;

  for (const exam of exams) {
    // Defaults that seed_content.js normally supplies. Publishing through the admin panel or
    // the seed script sets these; a raw document write does not, and the app filters on
    // isActive/isPublished, so a test without them is invisible.
    const { tests = [], ...examFields } = exam;
    ops.push({
      collection: 'exams',
      id: exam.id,
      data: { isActive: true, ...examFields },
    });
    for (const test of tests) {
      const { questions = [], ...testFields } = test;
      ops.push({
        collection: 'tests',
        id: test.id,
        data: {
          examId: exam.id,
          isActive: true,
          isPublished: true,
          ...testFields,
        },
      });
      for (const q of questions) {
        ops.push({ collection: 'questions', id: q.id, data: q });
        qCount++;
      }
    }
  }

  process.stdout.write(`writing ${ops.length} documents...`);
  await commit(ops);
  console.log(` done`);
  console.log(`exams: ${exams.length}, tests: ${ops.filter((o) => o.collection === 'tests').length}, questions: ${qCount}`);
}

main().catch((e) => { console.error('failed:', e.message); process.exit(1); });