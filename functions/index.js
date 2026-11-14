/*
 * Leaderboard aggregation.
 *
 * The client can read leaderboard entries and cannot write them (see firestore.rules), so
 * these documents only ever exist because this code wrote them. That is the whole point: a
 * board that users could write to ranks people by how well they forge a document.
 *
 * Only EXAM-mode attempts count. Practice has no negative marking and can be retried, so
 * ranking on it would reward whoever retook a test the most times rather than the strongest.
 */
const { onDocumentCreated, onDocumentDeleted, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");

setGlobalOptions({ region: "asia-south1", maxInstances: 10 });

admin.initializeApp();
const db = admin.firestore();

/**
 * ISO-8601 week key, e.g. 2026-W45. Computed from the Thursday of the week so that a
 * Monday-to-Sunday span that straddles a year boundary lands in the right year, which is
 * what ISO 8601 requires and what makes "this week" mean the same thing everywhere.
 */
function weekKey(millis) {
  const date = new Date(millis);
  const target = new Date(
    Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate())
  );
  const dayNr = (target.getUTCDay() + 6) % 7;
  target.setUTCDate(target.getUTCDate() - dayNr + 3);
  const firstThursday = new Date(Date.UTC(target.getUTCFullYear(), 0, 4));
  const firstDayNr = (firstThursday.getUTCDay() + 6) % 7;
  firstThursday.setUTCDate(firstThursday.getUTCDate() - firstDayNr + 3);
  const week =
    1 +
    Math.round(
      (target.getTime() - firstThursday.getTime()) / (7 * 24 * 3600 * 1000)
    );
  return `${target.getUTCFullYear()}-W${String(week).padStart(2, "0")}`;
}

/** Monday 00:00 UTC of the ISO week containing `millis`. */
function weekStartUtc(millis) {
  const date = new Date(millis);
  const dayNr = (date.getUTCDay() + 6) % 7;
  return Date.UTC(
    date.getUTCFullYear(),
    date.getUTCMonth(),
    date.getUTCDate() - dayNr
  );
}

/**
 * Percent of the maximum marks, so a 9/10 and a 27/30 are comparable. Negative marking can
 * push a raw score below zero; the percentage is allowed to go negative rather than being
 * clamped, because a board that hides the penalty is not measuring the same thing.
 */
function percent(scoreHundredths, maxScoreHundredths) {
  if (!maxScoreHundredths || maxScoreHundredths <= 0) return 0;
  return Math.round((scoreHundredths / maxScoreHundredths) * 10000) / 100;
}

/**
 * Percentile for a best score against a field.
 *
 * `better` is how many entries scored strictly higher, `entrants` is the field size.
 * Beating the whole field is the 100th percentile and the floor is 0, so a negative-marking
 * score that sits below everyone still reads as 0 rather than a negative percentile.
 *
 * Pure and exported so it can be unit-tested without the emulator.
 */
function computePercentile(better, entrants) {
  if (!entrants || entrants <= 0) return 0;
  const share = (entrants - better) / entrants;
  return Math.max(0, Math.min(100, Math.round(share * 10000) / 100));
}

/**
 * Recomputes the per-test board entry for one user, and the test's meta counters.
 *
 * Per-test rank is what a student means by "rank": the standing among everyone who took
 * this exact paper, not the exam as a whole.
 *
 * Percentile is the share of the field this best score beat. It is derived from the count of
 * entries with a strictly higher best percentage — one `count()` over the entries rather
 * than reading every entry — so the cost is bounded by Firestore's aggregation, not by how
 * many students have taken the test.
 *
 * Best-of merge: a retake must not lower a student's standing, or the board would punish
 * practice.
 */
async function recomputeTest(uid, testId, attempt) {
  const entryRef = db.doc(`testScores/${testId}/entries/${uid}`);
  const entries = db.collection(`testScores/${testId}/entries`);
  // `testScores/{testId}` is a document, so its immediate child path cannot be a document
  // too. The per-test meta lives in a `meta` collection.
  const metaRef = db.doc(`testScores/${testId}/meta/standing`);

  const score = attempt.scoreHundredths ?? 0;
  const max = attempt.maxScoreHundredths ?? 0;
  const pct = percent(score, max);

  const [entrySnap, metaSnap] = await Promise.all([entryRef.get(), metaRef.get()]);
  const entry = entrySnap.data() || {};
  const previousBest = entry.bestPercent ?? -Infinity;
  const isBest = pct > previousBest;

  // The count of entries is the field size. Incremented when this is a student's first
  // attempt; a retake changes the numerator (better/worse) but not the field.
  const isFirstAttempt = !entrySnap.exists;
  const entrants = Math.max(1, (metaSnap.data() || {}).total ?? 0) + (isFirstAttempt ? 1 : 0);

  const betterSnap = await entries.where("bestPercent", ">", pct).count().get();
  const percentile = computePercentile(betterSnap.data().count, entrants);

  const batch = db.batch();
  batch.set(
    entryRef,
    {
      uid,
      testId,
      bestPercent: isBest ? pct : previousBest,
      bestScoreHundredths: isBest ? score : (entry.bestScoreHundredths ?? 0),
      bestMaxScoreHundredths: isBest ? max : (entry.bestMaxScoreHundredths ?? 0),
      // Retakes are counted, but they never move the standing: that is what stops the board
      // from rewarding whoever refreshed the most times.
      attempts: (entry.attempts ?? 0) + 1,
      lastAttemptAtMs: attempt.submittedAtMs ?? Date.now(),
      percentile: Math.round(percentile * 100) / 100,
      entrants,
      updatedAtMs: Date.now(),
    },
    { merge: true }
  );
  batch.set(metaRef, { total: entrants, updatedAtMs: Date.now() }, { merge: true });
  await batch.commit();
}

// Exported for the Node test suite; the triggers above are what actually run.
module.exports.computePercentile = computePercentile;

function aggregate(attempts) {
  let best = null;
  let correct = 0;
  let total = 0;
  for (const attempt of attempts) {
    const score = attempt.scoreHundredths ?? 0;
    const max = attempt.maxScoreHundredths ?? 0;
    if (!best || score > best.scoreHundredths) {
      best = { scoreHundredths: score, maxScoreHundredths: max };
    }
    correct += attempt.correctCount ?? 0;
    total += attempt.totalQuestions ?? 0;
  }
  return {
    bestScoreHundredths: best ? best.scoreHundredths : 0,
    maxScoreHundredths: best ? best.maxScoreHundredths : 0,
    bestPercent: best ? percent(best.scoreHundredths, best.maxScoreHundredths) : 0,
    attempts: attempts.length,
    accuracyPercent: total > 0 ? Math.round((correct / total) * 10000) / 100 : 0
  };
}

/**
 * Recomputes one user's entries for one exam. Reads every attempt the user has and filters
 * in code rather than with a compound query, because a server-side `examId + score` sort
 * would need a composite index and a user's attempt list is small.
 */
async function recompute(uid, examId) {
  const [userSnap, attemptsSnap] = await Promise.all([
    db.doc(`users/${uid}`).get(),
    db.collection(`users/${uid}/attempts`).get()
  ]);

  const alias = (userSnap.get("alias") || "").trim() || `Prayas-${uid.slice(0, 6)}`;
  const all = attemptsSnap.docs
    .map((doc) => doc.data())
    .filter((row) => row.mode === "EXAM" && row.examId === examId);

  const now = Date.now();
  const startOfWeek = weekStartUtc(now);

  const allTime = aggregate(all);
  const weekly = aggregate(all.filter((row) => (row.submittedAtMs ?? 0) >= startOfWeek));

  const batch = db.batch();

  batch.set(db.doc(`leaderboard/${examId}/entries/${uid}`), {
    uid,
    alias,
    examId,
    ...allTime,
    updatedAtMs: now
  }, { merge: true });

  batch.set(
    db.doc(`weeklyLeaderboard/${weekKey(now)}/exams/${examId}/entries/${uid}`),
    { uid, alias, examId, week: weekKey(now), ...weekly, updatedAtMs: now },
    { merge: true }
  );

  await batch.commit();
}

/**
 * A new submission changes both boards. Written per exam, so an attempt for one exam never
 * rewrites another exam's entry.
 */
exports.onAttemptSubmitted = onDocumentCreated(
  "users/{uid}/attempts/{attemptId}",
  async (event) => {
    const attempt = event.data?.data();
    const uid = event.params.uid;
    if (!attempt || !uid || attempt.mode !== "EXAM" || !attempt.examId) return;
    await recompute(uid, attempt.examId);
    // Per-test standing is a separate board from the per-exam one, and only an exam-mode
    // attempt on a real test belongs on it.
    if (attempt.testId) {
      await recomputeTest(uid, attempt.testId, attempt);
    }
  }
);

/**
 * An alias change has to reach the board the user already appears on, otherwise the entry
 * keeps showing the name they replaced.
 */
exports.onProfileChanged = onDocumentUpdated("users/{uid}", async (event) => {
  const uid = event.params.uid;
  const before = event.data?.before.data() ?? {};
  const after = event.data?.after.data() ?? {};
  if (before.alias === after.alias) return;

  const exams = new Set();
  const attemptsSnap = await db.collection(`users/${uid}/attempts`).get();
  for (const doc of attemptsSnap.docs) {
    const row = doc.data();
    if (row.mode === "EXAM" && row.examId) exams.add(row.examId);
  }
  for (const examId of exams) {
    await recompute(uid, examId);
  }
});

/**
 * The profile document is the last thing deleteAccount() removes, so its delete is
 * the "account is gone" signal. Clean up the residue the client cannot reach:
 * question reports and every leaderboard entry the onAttemptSubmitted trigger wrote.
 * Weekly boards are intentionally left: old weeks age out of use, and sweeping every
 * past week is not worth a collection walk.
 */
exports.onProfileDeleted = onDocumentDeleted("users/{uid}", async (event) => {
  const uid = event.params.uid;
  const batch = db.batch();

  const reports = await db
    .collection("questionReports")
    .where("uid", "==", uid)
    .get();
  reports.forEach((report) => batch.delete(report.ref));

  const exams = await db.collection("exams").get();
  exams.forEach((exam) => {
    batch.delete(db.doc(`leaderboard/${exam.id}/entries/${uid}`));
  });

  await batch.commit();
});
