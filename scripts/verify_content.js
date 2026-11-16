#!/usr/bin/env node
/**
 * Reports what is actually in Firestore, per exam.
 *
 * The seed script knows how much it *wrote*; this knows what *landed*. They can disagree
 * (a pack published before the write order changed, an interrupted run, a manual edit in
 * the console), and the difference matters because the app shows an exam with no tests as
 * "nothing here yet" and a test with missing questions as a broken paper.
 *
 * Aggregation queries keep this cheap: a count is one read per thousand index entries,
 * not one per document.
 */
const { fromCliLogin } = require('./lib/firestore_rest');

const backend = fromCliLogin({ projectRoot: require('path').resolve(__dirname, '..') });

async function count(collection, field, value) {
  const response = await fetch(`${backend.base}:runAggregationQuery`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${await backend.token()}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      structuredAggregationQuery: {
        structuredQuery: {
          from: [{ collectionId: collection }],
          where: {
            fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: { stringValue: value } },
          },
        },
        aggregations: [{ alias: 'c', count: {} }],
      },
    }),
  });
  if (!response.ok) throw new Error(`${collection}: ${response.status} ${await response.text()}`);
  const payload = await response.json();
  return Number(payload[0].result.aggregateFields.c.integerValue);
}

async function run() {
  const response = await fetch(`${backend.base}:runQuery`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${await backend.token()}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ structuredQuery: { from: [{ collectionId: 'exams' }] } }),
  });
  if (!response.ok) throw new Error(`exams: ${response.status} ${await response.text()}`);
  const rows = await response.json();
  const exams = rows.filter((row) => row.document).map((row) => ({
    id: row.document.name.split('/').pop(),
    name: (row.document.fields.name && row.document.fields.name.stringValue) || '',
  }));

  console.log(`project: ${backend.projectId}`);
  console.log(`${exams.length} exams\n`);
  let totalTests = 0;
  let totalQuestions = 0;
  for (const exam of exams) {
    const tests = await count('tests', 'examId', exam.id);
    const questions = await count('questions', 'examId', exam.id);
    totalTests += tests;
    totalQuestions += questions;
    console.log(`${exam.name.padEnd(24)} ${String(tests).padStart(5)} tests  ${String(questions).padStart(7)} questions`);
  }
  console.log(`\n${'TOTAL'.padEnd(24)} ${String(totalTests).padStart(5)} tests  ${String(totalQuestions).padStart(7)} questions`);
}

run().catch((error) => {
  const quota = /RESOURCE_EXHAUSTED|Quota exceeded/i.test(error.message);
  console.error(
    quota
      ? 'verify failed: Firestore read quota reached (50,000/day on Spark). Try again after midnight Pacific.'
      : `verify failed: ${error.message}`
  );
  process.exit(1);
});