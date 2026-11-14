/*
 * Exercises firestore.rules against the Firestore emulator. Each case mirrors a read or
 * write the Android client performs, plus the attacks the rules are meant to stop.
 *
 * Run from the repo root: tools/rules-test/run.sh
 */
const assert = require('assert');
const fs = require('fs');
const path = require('path');

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require('@firebase/rules-unit-testing');
const {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  updateDoc,
  where,
} = require('firebase/firestore');

const RULES = fs.readFileSync(path.resolve(__dirname, '../../firestore.rules'), 'utf8');
const PROJECT = 'demo-prayasnow';

async function main() {
  const env = await initializeTestEnvironment({
    projectId: PROJECT,
    firestore: { rules: RULES, host: '127.0.0.1', port: 8080 },
  });

  const student = env.authenticatedContext('student-1', { email: 'student@example.com' }).firestore();
  const other = env.authenticatedContext('student-2', { email: 'other@example.com' }).firestore();
  const admin = env.authenticatedContext('admin-1', { email: 'admin@example.com' }).firestore();
  const anon = env.unauthenticatedContext().firestore();

  async function reset(seed) {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async (context) => {
      const db = context.firestore();
      await setDoc(doc(db, 'admins/admin-1'), { grantedAt: Date.now() });
      if (seed) await seed(db);
    });
  }

  const tests = [
    ['signed-in member reads the catalogue', async () => {
      await assertSucceeds(getDocs(collection(student, 'exams')));
      await assertSucceeds(getDocs(collection(student, 'tests')));
      await assertSucceeds(
        getDocs(query(collection(student, 'questions'), where('testId', '==', 'probe-test')))
      );
    }],

    ['signed-out reads are denied', async () => {
      await assertFails(getDocs(collection(anon, 'exams')));
      await assertFails(getDocs(collection(anon, 'tests')));
    }],

    ['a student cannot write the catalogue', async () => {
      await assertFails(setDoc(doc(student, 'exams/x'), { name: 'x' }));
      await assertFails(setDoc(doc(student, 'tests/x'), { title: 'x' }));
      await assertFails(setDoc(doc(student, 'questions/x'), { text: 'x' }));
    }],

    ['an admin writes the catalogue', async () => {
      await assertSucceeds(setDoc(doc(admin, 'exams/x'), { name: 'x', isActive: true }));
      await assertSucceeds(getDoc(doc(admin, 'exams/x')));
      await assertSucceeds(setDoc(doc(admin, 'questions/x'), { text: 'q', testId: 'probe-test' }));
    }],

    ['the admin registry is read-only', async () => {
      await assertSucceeds(getDoc(doc(admin, 'admins/admin-1')));
      await assertSucceeds(getDoc(doc(student, 'admins/student-1')));
      await assertFails(getDoc(doc(student, 'admins/admin-1')));
      await assertFails(setDoc(doc(student, 'admins/student-1'), { grantedAt: 1 }));
      await assertFails(setDoc(doc(admin, 'admins/admin-1'), { grantedAt: 1 }));
    }],

    ['profile create is limited to identity fields', async () => {
      await assertSucceeds(
        setDoc(doc(student, 'users/student-1'), {
          uid: 'student-1',
          email: 'student@example.com',
          displayName: 'Student',
          createdAt: 1,
          updatedAt: 1,
        })
      );
      await assertFails(
        setDoc(doc(other, 'users/student-2'), {
          uid: 'student-2',
          email: 'other@example.com',
          isAdmin: true,
        })
      );
    }],

    ['profile updates allowlist fields and freeze privilege flags', async () => {
      await env.withSecurityRulesDisabled(async (context) => {
        await setDoc(doc(context.firestore(), 'users/student-1'), {
          uid: 'student-1',
          email: 'student@example.com',
          displayName: 'Student',
          role: 'student',
          createdAt: 1,
          updatedAt: 1,
        });
      });
      await assertSucceeds(updateDoc(doc(student, 'users/student-1'), { displayName: 'New name', updatedAt: 2 }));
      await assertFails(updateDoc(doc(student, 'users/student-1'), { isAdmin: true }));
      await assertFails(updateDoc(doc(student, 'users/student-1'), { role: 'admin' }));
      await assertFails(updateDoc(doc(student, 'users/student-1'), { uid: 'student-2' }));
      await assertFails(updateDoc(doc(student, 'users/student-2'), { displayName: 'Hijack' }));
    }],

    ['a profile edit can create the document it edits', async () => {
      // updateProfile() merge-sets its patch. For an account whose profile was only ever
      // written offline, that write arrives as a create, and a create needs the uid the
      // document is keyed by.
      await assertSucceeds(
        setDoc(doc(student, 'users/student-1'), { uid: 'student-1', updatedAt: 2 }, { merge: true })
      );
      await assertFails(
        setDoc(doc(other, 'users/student-2'), { updatedAt: 3 }, { merge: true })
      );
    }],

    ['only the owner can delete a profile', async () => {
      const mine = { uid: 'student-1', email: 'student@example.com', createdAt: 1, updatedAt: 1 };
      const theirs = { uid: 'student-2', email: 'other@example.com', createdAt: 1, updatedAt: 1 };
      await assertSucceeds(setDoc(doc(student, 'users/student-1'), mine));
      await assertSucceeds(setDoc(doc(other, 'users/student-2'), theirs));
      await assertFails(deleteDoc(doc(student, 'users/student-2')));
      await assertSucceeds(deleteDoc(doc(student, 'users/student-1')));
    }],

    ['sessions are owner-only and validated', async () => {
      const session = doc(student, 'users/student-1/sessions/probe-test');
      await assertSucceeds(
        setDoc(session, {
          testId: 'probe-test',
          startedAtMs: Date.now(),
          updatedAtMs: Date.now(),
          responses: {},
          currentIndex: 0,
        })
      );
      await assertSucceeds(getDoc(session));
      await assertSucceeds(updateDoc(session, { currentIndex: 3, updatedAtMs: Date.now() }));
      await assertFails(
        setDoc(doc(student, 'users/student-1/sessions/no-timestamps'), { testId: 'x' })
      );
      await assertFails(getDoc(doc(other, 'users/student-1/sessions/probe-test')));
      await assertFails(
        setDoc(doc(other, 'users/student-1/sessions/hijack'), {
          testId: 'x',
          startedAtMs: 1,
          updatedAtMs: 1,
        })
      );
      await assertSucceeds(deleteDoc(session));
    }],

    ['attempts are create-only and range-checked', async () => {
      const base = {
        testId: 'probe-test',
        submittedAtMs: 1,
        totalQuestions: 1,
        correctCount: 0,
        incorrectCount: 1,
        unattemptedCount: 0,
        scoreHundredths: -33,
        maxScoreHundredths: 100,
      };
      const good = doc(student, 'users/student-1/attempts/a1');
      await assertSucceeds(setDoc(good, base));
      await assertSucceeds(getDoc(good));
      await assertFails(updateDoc(good, { scoreHundredths: 100 }));
      await assertFails(
        setDoc(doc(student, 'users/student-1/attempts/too-high'), {
          ...base,
          scoreHundredths: 101,
        })
      );
      await assertFails(
        setDoc(doc(student, 'users/student-1/attempts/too-negative'), {
          ...base,
          scoreHundredths: -101,
        })
      );
      await assertFails(getDoc(doc(other, 'users/student-1/attempts/a1')));
      await assertSucceeds(deleteDoc(good));
    }],

    ['bookmarks are owner-only and validated', async () => {
      const bookmark = doc(student, 'users/student-1/bookmarks/q1');
      await assertSucceeds(
        setDoc(bookmark, {
          questionId: 'q1',
          testId: 'probe-test',
          text: 'Probe question',
          options: ['a', 'b'],
          correctIndex: 0,
          createdAtMs: 1,
        })
      );
      await assertSucceeds(deleteDoc(bookmark));
      await assertFails(
        setDoc(doc(student, 'users/student-1/bookmarks/q2'), { questionId: 'q2', options: [] })
      );
      await assertFails(getDoc(doc(other, 'users/student-1/bookmarks/q1')));
    }],

    ['legacy user paths reject writes but allow the owner to delete them', async () => {
      await env.withSecurityRulesDisabled(async (context) => {
        await setDoc(doc(context.firestore(), 'users/student-1/progress/quiz-1'), { score: 1 });
      });
      await assertSucceeds(getDoc(doc(student, 'users/student-1/progress/quiz-1')));
      await assertFails(setDoc(doc(student, 'users/student-1/progress/quiz-1'), { score: 2 }));
      await assertFails(setDoc(doc(student, 'users/student-1/quiz_attempts/a1'), { score: 2 }));
      await assertFails(getDoc(doc(other, 'users/student-1/progress/quiz-1')));
      await assertFails(deleteDoc(doc(other, 'users/student-1/progress/quiz-1')));
      // deleteAccount() walks these after the current ones, so a stranger must not be able to
      // clear them but the owner must be able to, or the data outlives the account.
      await assertSucceeds(deleteDoc(doc(student, 'users/student-1/progress/quiz-1')));
    }],

    ['legacy content paths stay member-readable', async () => {
      await assertSucceeds(getDocs(collection(student, 'subjects')));
      await assertSucceeds(getDocs(collection(student, 'quizzes')));
      await assertSucceeds(getDocs(collection(student, 'shared_quizzes')));
      await assertFails(getDocs(collection(anon, 'subjects')));
    }],
    ['a member can file a report and read the queue', async () => {
      await setDoc(doc(student, 'questionReports/r1'), {
        questionId: 'probe-question',
        testId: 'probe-test',
        examId: 'probe-exam',
        uid: 'student-1',
        reason: 'WRONG_ANSWER',
        comment: 'The key says B but the cited chapter says C.',
        questionText: 'Sample question',
        markedAnswer: 'B',
        status: 'OPEN',
        createdAtMs: 1,
        updatedAtMs: 1,
        resolvedBy: '',
        resolutionNote: ''
      });
      await assertSucceeds(getDoc(doc(student, 'questionReports/r1')));
      await assertSucceeds(
        getDocs(query(collection(admin, 'questionReports'), where('status', '==', 'OPEN')))
      );
    }],

    ['reports cannot be filed as someone else or closed by the reporter', async () => {
      const base = {
        questionId: 'q', testId: 't', examId: 'e', reason: 'LANGUAGE',
        comment: '', status: 'OPEN', createdAtMs: 1, updatedAtMs: 1
      };
      await assertFails(setDoc(doc(student, 'questionReports/x1'), { ...base, uid: 'student-2' }));
      await assertFails(setDoc(doc(student, 'questionReports/x2'), { ...base, uid: 'student-1', reason: 'MAKE_IT_GO_AWAY' }));
      await assertFails(setDoc(doc(student, 'questionReports/x3'), { ...base, uid: 'student-1', status: 'RESOLVED' }));
      await assertFails(setDoc(doc(anon, 'questionReports/x4'), { ...base, uid: 'student-1' }));

      await setDoc(doc(student, 'questionReports/x5'), { ...base, uid: 'student-1' });
      await assertFails(updateDoc(doc(student, 'questionReports/x5'), { status: 'DISMISSED' }));
      await assertFails(getDoc(doc(other, 'questionReports/x5')));
      await assertSucceeds(updateDoc(doc(admin, 'questionReports/x5'), { status: 'DISMISSED' }));
      await assertFails(deleteDoc(doc(admin, 'questionReports/x5')));
      // A reporter may retract their own report (and account cleanup relies on reports
      // being deletable), but nobody else may delete one.
      await assertSucceeds(deleteDoc(doc(student, 'questionReports/x5')));
      await setDoc(doc(student, 'questionReports/x6'), { ...base, uid: 'student-1' });
      await assertFails(deleteDoc(doc(other, 'questionReports/x6')));
    }],
    ['the leaderboard is read-only for every client', async () => {
      const seeded = {
        uid: 'student-1', alias: 'Prayas-1234',
        bestScoreHundredths: 900, maxScoreHundredths: 1000, updatedAtMs: 1
      };
      await env.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await setDoc(doc(db, 'leaderboard', 'rrb-ntpc', 'entries', 'student-1'), seeded);
        await setDoc(
          doc(db, 'weeklyLeaderboard', '2026-W44', 'exams', 'rrb-ntpc', 'entries', 'student-1'),
          seeded
        );
      });
      const entry = ['leaderboard', 'rrb-ntpc', 'entries', 'student-1'];
      const weeklyEntry = [
        'weeklyLeaderboard', '2026-W44', 'exams', 'rrb-ntpc', 'entries', 'student-1'
      ];
      await assertSucceeds(getDoc(doc(student, ...entry)));
      await assertSucceeds(getDoc(doc(student, ...weeklyEntry)));
      await assertFails(getDoc(doc(anon, ...entry)));
      // Not even an admin: only the server, which bypasses rules entirely, may write here.
      await assertFails(setDoc(
        doc(student, 'leaderboard', 'rrb-ntpc', 'entries', 'student-2'),
        { uid: 'student-2', alias: 'hijack', bestScoreHundredths: 100000,
          maxScoreHundredths: 1000, updatedAtMs: 1 }
      ));
      await assertFails(updateDoc(
        doc(admin, 'leaderboard', 'rrb-ntpc', 'entries', 'student-1'),
        { bestScoreHundredths: 100000 }
      ));
      await assertFails(deleteDoc(
        doc(admin, 'leaderboard', 'rrb-ntpc', 'entries', 'student-1')
      ));
    }],
  ];

  let failures = 0;
  for (const [name, run] of tests) {
    try {
      await reset();
      await run();
      console.log(`  ok    ${name}`);
    } catch (error) {
      failures += 1;
      console.log(`  FAIL  ${name}`);
      const message = error instanceof assert.AssertionError ? error.message : error.stack || String(error);
      console.log(
        message
          .split('\n')
          .map((line) => `        ${line}`)
          .join('\n')
      );
    }
  }

  await env.cleanup();
  console.log(`\n${tests.length - failures}/${tests.length} rules cases passed`);
  if (failures > 0) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
