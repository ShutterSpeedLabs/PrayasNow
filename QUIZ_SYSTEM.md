# Quiz system

How content is modelled and authored, how a test is taken and scored, and how each user's
data is stored. Setup and release steps live in [README.md](README.md).

## Content model

Three levels, in that order: **exam → test → question**.

- An *exam* is what a student signs up for: `CBSE Class 6`, `UPSC Civil Services`,
  `SSC CGL`.
- A *test* is one paper inside an exam: a practice set, a sectional, a full mock, a daily
  quiz.
- A *question* belongs to exactly one test and one section inside it.

### `exams/{examId}`

| Field | Type | Notes |
| --- | --- | --- |
| `id` | string | Same as the document id |
| `name`, `shortName` | string | Header and compact list label |
| `description` | string | Exam detail screen |
| `category` | string | `SCHOOL`, `COMPETITIVE` or `CURRENT_AFFAIRS`; drives the Exams screen grouping and filters |
| `groupName` | string | Sub-label under the name, e.g. `CBSE` |
| `iconName`, `color` | string | Presentation metadata; unknown icons fall back to `quiz` |
| `sortOrder` | number | List order |
| `isActive` | boolean | Soft delete |

### `tests/{testId}`

| Field | Type | Notes |
| --- | --- | --- |
| `id`, `examId` | string | Parent exam |
| `title`, `description` | string | |
| `type` | string | `PRACTICE`, `SECTIONAL`, `FULL_MOCK`, `DAILY_QUIZ`; shown as a badge |
| `durationMinutes` | number | `0` means untimed |
| `negativeMarkingPercent` | number | Percentage of the question's points deducted for a wrong answer; `0` for none |
| `sections` | array | `{id, name, subjectName}`. Questions reference a section id |
| `questionCount`, `maxMarks` | number | Aggregates refreshed by `ContentRepository.refreshTestAggregates` after every question save |
| `difficulty` | string | Display only |
| `isPublished`, `isActive` | both true | Required before a student sees the test |
| `scheduledForMs` | timestamp | Optional future release time |
| `sortOrder` | number | Order inside the exam |
| `titleHi`, `descriptionHi` | string | Hindi copy, unused by the English UI but carried so a locale switch is a display change only |

### `questions/{questionId}`

| Field | Type | Notes |
| --- | --- | --- |
| `id`, `testId`, `examId` | string | `examId` is denormalised so admin queries can filter by exam |
| `sectionId`, `sectionName` | string | Section membership and its display label |
| `text` | string | Prompt |
| `options` | array | Two or more entries |
| `correctOptionIndex` | number | Index into `options`. Exactly the thing practice-first grading needs on the device |
| `explanation` | string | Shown after answering in practice mode and in the result solutions |
| `points` | number | Marks awarded for a correct answer; defaults to 1 |
| `topic` | string | Key for the topic analysis on the result screen |
| `difficulty` | string | `EASY`, `MEDIUM`, `HARD` |
| `orderIndex` | number | Position inside the test |
| `isActive` | boolean | Soft delete |
| `imageUrl` | string | Optional http(s) image rendered above the options; empty for text-only questions. |
| `textHi`, `optionsHi`, `explanationHi` | | Hindi copy |

A student-facing read is always `isActive` (and, for tests, `isPublished`) filtered in
Room, not in the query, so documents written before those fields existed still load.

## Authoring and content pipeline

1. **Bundled starter bank.** `app/src/main/assets/sample_content_school.json` and
   `sample_content_competitive.json` ship with the APK. On a cold start with an empty
   catalogue, `ContentRepository.seedIfEmpty()` parses and inserts them into Room, so a
   brand-new install has something to practise with no connection.
2. **Firestore replaces the catalogue.** `syncCatalogue()` reads `exams` and `tests` and,
   when Firestore has any exams, swaps the local catalogue for the remote one. Questions
   are *not* bulk-downloaded; `questions(testId)` fetches a test's questions when it is
   opened and caches them.
3. **Bulk import.** The admin panel's importer takes the same JSON shape as the bundled
   packs (`{"exams": [{…, "tests": [{…, "questions": […]}]}]}`), validates it, and writes
   it in batches of 400 with `set()` on stable ids — importing the same file twice updates
   in place instead of duplicating.
4. **Single-object authoring.** `saveExam`, `saveTest`, `saveQuestion` write one document
   and mirror it into Room. Deleting is always a soft `isActive = false`.

`parseContentPack` never throws: it returns the pack plus a list of human-readable errors,
and the importer refuses to write anything unless that list is empty.

### Required indexes

`firestore.indexes.json` defines one composite index:

| Collection group | Fields | Used by |
| --- | --- | --- |
| `attempts` | `testId` asc, `submittedAtMs` desc | `latestAttempt` fallback when the mirror has no copy |

Everything else is served by automatic single-field indexes.

## Taking a test

`TestDetailScreen` offers two modes and the player is the same screen for both:

- **Exam mode** — a countdown when the test is timed, a question palette, mark for review,
  no feedback while answering, and negative marking applied on submit.
- **Practice mode** — instant correct/incorrect feedback with the explanation, answers can
  be changed, and negative marking is switched off regardless of the test's setting.

The flow:

1. `PlayerViewModel` loads the test's questions and either resumes the saved session or
   starts a new one.
2. Every answer, review mark and navigation change rewrites the whole session snapshot into
   Room and the outbox in one transaction. Leaving mid-test is never a question.
3. Submit grades once, writes the immutable attempt, deletes the session, and only then
   navigates to the result — so a result screen always has data.
4. If the clock runs out the same submit path runs automatically.

## Per-test ranking

`functions/index.js` writes two boards from each exam-mode attempt:

| Path | Purpose |
| --- | --- |
| `testScores/{testId}/entries/{uid}` | That student's best score, best percentage, attempt count and percentile on one test |
| `testScores/{testId}/meta/standing` | The field size, used as the percentile denominator |

`percentile` is the share of the field a best score beat, from one `count()` over entries
with a strictly higher `bestPercent`. Best-of merge: a worse retake never lowers a student's
standing, so the board does not punish practice. `computePercentile` is exported and covered
by `functions/percentile.test.js` (`npm test` in `functions/`).

A test with one taker is the 100th percentile. The result screen shows rank only when the
Cloud Function has written an entry, because a just-submitted attempt usually has none yet —
that is "not ranked yet", not an error.

## Private notes on a question

`QuestionNote` (in `data/Attempt.kt`) is the one piece of user content that is not derived
from an attempt:
a note is written while the student is stuck, not when they submit.

- Stored at `users/{uid}/notes/{questionId}`, mirrored in Room (`question_notes`, schema v13)
  and delivered through the same outbox as every other write, so a note written offline still
  reaches Firestore.
- Rules: owner read/create/update/delete, `body` capped at 4000 characters, and never
  readable by anyone else. Where a student admits what they did not understand is not
  something to show a leaderboard.
- The note button is on each solution card and the note renders inline on that solution, so it
  is read where it was written. Saving an empty body deletes the note rather than storing a
  blank one.

## Sharing a result

`ui/ShareCardExporter.kt` draws the card into a PNG in `cache/shared_cards/` and hands it to
the share sheet as a `content://` URI through `FileProvider` (declared in the manifest,
scoped to that one directory). No storage permission is required.

The card is a `ComposeView` rendered offscreen at a fixed 360dp × 320dp and translated far
outside the window. It is deliberately *not* inside the result's column: as a child it takes
real vertical space and pushes the tab row and analysis off the bottom of a phone screen.
The card's text comes from `data/ShareCard.kt`, which is unit-tested (`ShareCardTest`); the
PNG itself is verified on-device by `ShareCardExportTest`, which asserts a real PNG lands in
the cache.

## The learning loop

`data/MistakeBook.kt` derives the mistake notebook and topic mastery from the attempt
history. Everything is pure, so the rules are unit-tested (`MistakeBookTest`) rather than
observed on a device, and none of it needs a new Firestore collection.

- **Mistake notebook** (`mistakeNotebook`): every question answered incorrectly, newest
  first, with the running count of how often it went wrong. A question wrong more than once
  is the highest-value revision item, so the count is carried rather than recomputed.
- **Topic mastery** (`topicMastery`): accuracy *and* coverage per topic. Coverage is measured
  as questions attempted against a target of four, not `correct/attempted` — that ratio is
  always 100% once every seen question was answered, so it would report full coverage after
  one question and never rise again. A topic with no attempts is treated as unknown, not
  mastered.
- **Weak topics** (`weakestTopics`): sorted weakest first, established weaknesses ahead of
  topics never attempted.
- **Topic practice**: the notebook resolves a topic to the test whose questions best cover it,
  then the player filters that test to the topic and runs it as untimed practice. No new
  collection, no separate player, and the result screen and history keep working unchanged.

### Spaced repetition

`data/ReviewScheduling.kt` is a simplified SM-2, pure so the rules are unit-tested
(`ReviewSchedulingTest`) rather than observed over weeks. `review_items` (Room v11) holds the
schedule; **the schedule is never uploaded** — it is a study aid, not an assessment record, so
it stays in the mirror and works with no connection.

- **AGAIN** drops the ease factor, counts a lapse, and brings the card back in ten minutes
  (same sitting), because a forgotten item must be seen again now to have any effect.
- The first successful recall uses a fixed base day; after that the interval is multiplied by
  ease, then adjusted by grade (HARD ×0.6, EASY ×1.3).
- Ease is clamped to 1.3–2.8 and the interval to 1–365 days, so a bad run cannot make an item
  come back every minute and a good run cannot push it past a year.
- The queue is built from saved questions **and** past mistakes, because those are the two
  things a student most needs to see again. The card body reads the question from the attempt
  and question caches, so an edited question is always shown as it currently reads.

## Offline search

`question_fts` (Room v12) is an FTS4 index over the question mirror. It is **rebuilt locally**
from Room on the home screen and after a catalogue sync, so search is a local read and works
with no connection — the differentiator, since every competitor's search is a round trip.

- `toFtsQuery()` turns the search box into a safe MATCH expression: everything that is not a
  letter, digit or **combining mark** is dropped, and each word becomes a prefix term.
- Combining marks are kept deliberately. `Character.isLetterOrDigit` rejects the Devanagari
  virama, which would silently rewrite प्र as र and break Hindi search; the Unicode combining
  categories are allowed through.
- Operator words are safe because FTS4 operators must not be followed by `*`, and every term
  here is prefixed. So `AND OR NOT` is three ordinary words, not a boolean expression.
- `FtsQueryTest` pins the sanitising rules; `SearchFlowTest` verifies on a device that a query
  for a bundled topic actually returns results (which also proves the index was populated).

## Syllabus coverage

`data/SyllabusCoverage.kt` derives which topics a student has met, per exam. The tracker leads
with **untouched** topics, because a tracker that only shows what the student already practises
tells them nothing they did not know. Derived from the frozen attempt history, so it works
offline and needs no new collection.

`data/AdaptivePractice.kt` answers *at what level* to practise, which is the question the other
two learning features do not: the notebook says *what*, spaced repetition says *when*.

- `difficultyAccuracy(attempts)` — accuracy per EASY/MEDIUM/HARD, skipping bands with no
  attempts. A band never seen is omitted, because "never shown a hard question" is a different
  claim from "failed every hard question"; reporting it as 0% would make the engine refuse to
  ever introduce harder material.
- `targetDifficulty(attempts)` — the highest band mastered at 75%, and **one band above that if
  every measured band is mastered**. A student at 100% on everything they have seen should not be
  handed the same paper forever. If nothing is mastered, the target is the easiest band actually
  met — a student failing everything is not served by the hardest paper.
- `selectAdaptiveQuestions(...)` — nearest band first, then wrong before unseen before
  already-correct, then bank order. Deterministic, so a session is reproducible and a student
  can see whether the last one moved their accuracy.
- `testIdForDifficulty(...)` — the richest test for the target band, so the session is full
  rather than falling back to a different level.

## Adaptive practice

The player gains a `difficulty` route argument alongside the existing `topic` one; both produce
an untimed, unranked practice run (`isGenerated`). No new collection, and no Firestore change.

## Grading

`data/AttemptGrading.kt` is the single source of truth, and it works in **hundredths of a
mark** so a −0.33 penalty is exact rather than a rounded float.

- `maxScoreHundredths = Σ max(points, 1) × 100` over the served questions.
- A response is correct when `selectedIndex == correctIndex`; anything else is unattempted.
- A wrong answer in exam mode subtracts `points × 100 × negativeMarkingPercent / 100`.
- Practice mode forces the penalty to zero.
- `scoreHundredths` can therefore be negative, and the rules allow it.
- Section and topic results are accumulated in the same pass, so the result screen never
  recomputes anything.
- `SectionResult.timeSpentMs` buckets each question's accumulated time into its section in
  that same pass.
- Answers are keyed by question id, not position, so reordering a test cannot move an
  answer onto another question.

### The clock and per-question time

The countdown is driven by a monotonic `SystemClock.elapsedRealtime()` anchor, so a device
clock correction (NTP, time zone, manual change) cannot speed up or slow down an exam. The
persisted `updatedAtMs` stamp stays wall-clock — it has to survive a reboot — and its delta is
clamped at zero, so a clock that appears to run backwards never *gains* time.

`QuestionResponse.timeSpentMs` is accumulated while a question is on screen and banked when the
student navigates away, submits, or the player goes to the background. The player persists once
on `ON_STOP`, so an answer given immediately before backgrounding is not lost with the up-to-15s
ticker window.

Grading happens on the device. Anyone who can read `questions/{id}` can read
`correctOptionIndex`; hiding answers would require server-side grading.

## Per-user data

| Path | Purpose | Mutability |
| --- | --- | --- |
| `users/{uid}` | Identity only: `uid`, `email`, `username`, `displayName`, `photoUrl`, `createdAt`, `updatedAt` | Owner-writable within an allowlist |
| `admins/{uid}` | Presence grants admin rights | No client write, from any account |
| `users/{uid}/sessions/{testId}` | The one resumable run per test | Rewritten as a whole snapshot |
| `users/{uid}/attempts/{attemptId}` | A submitted, scored run, with frozen question copies | Create-only; never updated |
| `users/{uid}/bookmarks/{questionId}` | A saved question for revision | Owner read/write |

Admin rights are the *existence* of `admins/{uid}`. `users/{uid}.isAdmin` is never trusted,
which is what stops a signed-in account from promoting itself by editing its own profile.

Attempts embed the questions as they were when the run happened, so editing a test never
rewrites a historical result.

### Offline downloads

`cached_downloads` (Room, schema v10) records the tests a student explicitly downloaded. The
catalogue sync mirrors exams and tests only — never their questions — so without this a test
opened for the first time with no connection has an empty question cache and says "no
questions yet". `ContentRepository.downloadTest(testId)` fetches and caches the questions,
then writes the marker; the test detail screen offers the action and flips to "Remove".

## Offline mirror and outbox

Room (schema v12, exported to `app/schemas/`) mirrors the profile, the catalogue, offline
downloads, the spaced-repetition queue, the offline search index, sessions, attempts,
bookmarks and an `outbox` queue.

- Every per-user write puts the row and its outbox entry in the same transaction, then
  schedules a connected WorkManager job.
- An outbox row is keyed `KIND|uid|docId`, so re-saving the same session replaces the
  earlier payload instead of growing the queue.
- `createdAtMs` is forced strictly increasing per user (`max(now, newest + 1)`): a submit
  and the session reset that follows can land in the same millisecond, and delivering them
  out of order would resurrect a finished run remotely.
- `OutboxSync.flush()` delivers oldest-first, 20 at a time, up to 10 batches, with
  exponential backoff.
- `UNAVAILABLE`, `DEADLINE_EXCEEDED`, `INTERNAL`, `UNKNOWN`, `ABORTED`, `CANCELLED`,
  `RESOURCE_EXHAUSTED`, `UNAUTHENTICATED` and a client-side timeout are retried. A
  permission or payload rejection is permanent: the entry is dropped and logged, because
  retrying a rejected write forever only hides the reason it was rejected. The Room mirror
  keeps the user's data either way.

Reads are Room-first and reactive. Firestore is consulted for the newest copy and for
documents the mirror does not have. **Every remote read is bounded by a 10-second
deadline** (`repository/Remote.kt`) — a wedged Firestore call returns null and the caller
serves the mirror, instead of parking a screen on a spinner forever.

## Security rules

`firestore.rules` (see `FirestoreRulesTest`, which checks the *deployed* copy):

- `admins/{uid}`: readable by its subject or an admin; never client-writable.
- `exams`, `tests`, `questions`: read for any signed-in user, write for admins only.
- `leaderboard/{examId}/entries/{uid}` and `weeklyLeaderboard/...`: signed-in read, every
  client write refused; written only by `onAttemptSubmitted`.
- `testScores/{testId}/entries/{uid}` and `testScores/{testId}/meta/{doc}`: signed-in read,
  every client write refused; written only by `recomputeTest`. This is the per-test rank and
  percentile, so a client that could write it could rank itself first.
- `users/{uid}`: owner read/write with a create field allowlist; updates cannot touch `uid`,
  `createdAt`, `role` or `isAdmin`. Owner delete is allowed because Play requires in-app
  account deletion.
- `users/{uid}/sessions/{testId}`: owner-only, with the timestamp fields required.
- `users/{uid}/attempts/{attemptId}`: owner read and create, no update; creation is
  range-checked (`-maxScore ≤ score ≤ maxScore`, integers). Owner delete so account
  deletion can clear history.
- `users/{uid}/bookmarks/{questionId}`: owner-only.
- Legacy `subjects`, `quizzes`, `shared_quizzes` and the old per-user progress paths stay
  readable so an un-updated install does not hard-fail; none of them accept client writes
  from a student.

## Tests

JVM (`app/src/test`, `./gradlew :app:testDebugUnitTest`):

- `AttemptGradingTest` — all-correct, partial, unanswered, negative marking, practice
  override, id-keyed answers, empty test, section time, legacy attempt with no time.
- `ResultAnalyticsTest` — per-question timings, difficulty bands, accuracy excluding
  unattempted, omitted bands, points scaling, percent delta.
- `PlayerTimingTest` — the pure clock helpers: delta accumulation, skips, no
  double-banking, a clock that appears to run backwards.
- `ShareCardTest` — the share text: score, counts, rank present and absent, and that a
  result with no rank does not claim one.
- `MistakeBookTest` — the learning loop: wrong-answer collection, wrong-count collapsing,
  topic mastery (accuracy vs coverage), weakest-topic ordering, and practice selection.
- `ReviewSchedulingTest` — the SM-2 rules: interval growth, grade effects, lapse handling,
  and the ease and interval bounds.
- `AdaptivePracticeTest` — accuracy per band, promotion to the band above, the no-history
  default, demotion when nothing is mastered, and deterministic band-aware selection.
- `FtsQueryTest` — the search sanitiser: prefix terms, operator characters, punctuation-only
  input, and the Devanagari combining-mark case.
- `SyllabusCoverageTest` — untouched topics, partial and full coverage, and the "wrong then
  right counts as met" rule.
- `ContentPackTest` — bundled packs parse and validate, and malformed input reports errors
  instead of throwing.
- `OutboxOrderingTest` — first write, same-millisecond ordering, backwards clock,
  submit-then-reset.

Instrumented (`app/src/androidTest`, run on a device with
`./gradlew :app:connectedDebugAndroidTest`):

- `LoginFlowTest` — sign-up reaches Home; asserts the form really exposes its text fields
  to accessibility.
- `Phase1TimingAndDownloadTest` — an offline download flips the test to "Remove", and an
  answer plus the clock survive a trip through the background before the result loads.
- `ShareCardExportTest` — the share action writes a real PNG into the cache.
- `MistakesFlowTest` — a practice run answered "A" throughout produces wrong answers, and
  the notebook then offers a weak topic to practise.
- `ReviewFlowTest` — after a run with mistakes, the review session shows a card, reveals the
  answer, accepts a grade, and advances.
- `AdaptivePracticeFlowTest` — the notebook offers the adaptive entry (or its honest empty
  state for a new account), and starting a run reaches the player.
- `SearchFlowTest` — a query for a bundled topic returns real results, which also proves the
  FTS index was populated from Room.
- `SyllabusFlowTest` — an exam's syllabus renders coverage, a topic list, or an honest empty
  state, never a blank screen.
- `PracticeFlowTest` — browse → test → 10 practice answers with feedback → submit →
  result summary/analysis/solutions → bookmark → history → profile → saved questions.
- `ExamModeFlowTest` — timed test with negative marking: clock, mark for review, palette
  counts, submit confirmation, and a −0.33 result.
- `AccountLifecycleTest` — sign up, sign out, sign back in, delete account, and confirm the
  deleted account can no longer sign in.
- `FirestoreRulesTest` — exercises every path the client needs against the deployed rules
  and asserts the negative cases stay denied, including the leaderboard and per-test score
  boards.

The instrumented flows save a screenshot per step to
`/sdcard/Android/data/<applicationId>/files/e2e/` for review.

## Limitations and next steps

- Server-side grading (Cloud Functions or App Check + callable) if answers must be hidden.
- Hindi copy is stored but not surfaced; the UI has no language switch yet.
- A two-device conflict policy for the same resumable session; the last mirror write wins.
