# Quiz system

How content is authored, how a quiz is taken and scored, and how each user's progress is
stored. The companion document for setup steps is [README.md](README.md).

## Content model

### `subjects/{subjectId}`

| Field | Type | Notes |
| --- | --- | --- |
| `id` | string | Same as the document id |
| `name`, `description` | string | Shown on Home and the subject header |
| `iconName`, `color` | string | Presentation metadata |
| `sortOrder` | number | Home list order |
| `isActive` | boolean | Inactive subjects are hidden from students |
| `quizCount` | number | Informational only |

### `quizzes/{quizId}`

| Field | Type | Notes |
| --- | --- | --- |
| `title`, `description` | string | |
| `subjectId` | string | Parent subject |
| `difficulty` | string | `EASY`, `MEDIUM`, `HARD`; display only |
| `timeLimit` | number | Minutes; `0` means untimed. The timer multiplies this by 60 |
| `questionIds` | array | Authoritative membership, maintained by question saves |
| `totalQuestions` | number | Legacy display field; listings count `questionIds` |
| `isPublished` | boolean | Must be true for students to see the quiz |
| `isActive` | boolean | Soft-delete flag |
| `createdAt` | timestamp | Default ordering |

A student sees a quiz only when `subjectId` matches, `isActive == true` **and**
`isPublished == true`.

### `questions/{questionId}`

| Field | Type | Notes |
| --- | --- | --- |
| `quizId` | string | The quiz this question belongs to |
| `subjectId`, `quizTitle` | string | Denormalised for display |
| `question` | string | Prompt |
| `options` | array of strings | At least one is required; empty options are dropped |
| `correctAnswer` | string | Compared with `trim()`; `answer` is accepted as a legacy alias |
| `explanation` | string | Shown after answering and in the result review |
| `points` | number | Defaults to 1; a correct answer adds this to the score |
| `difficulty`, `tags`, `imageUrl` | | Metadata; images are not rendered yet |
| `isActive` | boolean | Inactive questions are removed from the served set |
| `createdAt` | timestamp | Student query orders questions by this ascending |

The student query is `questions.whereEqualTo("quizId", quizId).orderBy("createdAt", ASC)`.
Deactivated rows are filtered client-side so documents written before `isActive` existed
still load.

### Authoring invariants

All writes go through `FirebaseQuizDataRepository`:

- Creating a question writes the question document and appends its id to the parent
  quiz's `questionIds` in one batch.
- Moving a question to another quiz removes it from the old parent and adds it to the new
  parent in the same batch.
- Deactivating a question sets `isActive = false` and removes it from `questionIds`.
- Updating a quiz merges only the form-owned fields, so it cannot detach questions or
  reset `createdAt`.
- Deleting a subject, quiz or question is a soft delete (`isActive = false`). Nothing is
  permanently removed from the client.

`questionIds` is what the browse screen counts. `totalQuestions` and `totalPoints` are
informational and can drift; do not use them for grading.

### Required indexes

`firestore.indexes.json` defines:

| Collection | Fields | Used by |
| --- | --- | --- |
| `questions` | `quizId` asc, `createdAt` asc | Taking a quiz |
| `questions` | `isActive` asc, `createdAt` desc | Admin question feed |
| `subjects` | `isActive` asc, `sortOrder` asc | Home subjects |
| `attempts` | `quizId` asc, `submittedAtMs` desc | Latest result fallback |

## Taking a quiz

1. `QuizTakingScreen` asks `QuizViewModel.loadQuiz(quizId)`.
2. `QuizRepository.getQuizQuestions` serves the Room copy when it is younger than five
   minutes, otherwise queries Firestore, replaces the cache, and returns the rows. On a
   network failure it serves a stale copy if one exists; with no questions at all it
   reports that the quiz is empty instead of inventing content.
3. `QuizRepository.getQuizMeta` supplies the title and `timeLimitMinutes`.
4. If a saved run exists and is not `SUBMITTED`, its answers, current index and original
   `startedAtMs` are restored; otherwise the run starts at question 0.
5. Selecting an option locks that question (answers cannot be changed), shows
   correct/incorrect immediately, and writes the whole resume snapshot locally plus to
   the outbox.
6. "Next" moves forward, restoring any previously saved answer for that question.
7. "Finish", or the timer reaching zero, grades all answers once and writes the attempt.
   Navigation happens only after the local write succeeds, so the result screen always
   has data.

A run whose saved state is `SUBMITTED` is never resumed: `loadQuiz` deletes that resume
document before starting the retry, so a previous run's answers cannot leak into the new
one.

## Grading

`data/AttemptGrading.kt` is the single source of truth:

- `maxScore = sum(points)` over the questions that were served.
- An answered question is correct when `selectedText.trim() == answer.trim()`.
- `score = sum(points)` of the correct questions.
- `correctCount` counts correct questions; unanswered questions are not correct.
- `selections` records the selected option index for every answered question, keyed by
  stable question id.

Answers are keyed by `firebaseId`, falling back to `q_<rowId>` for a row that has no
Firestore id, so a question list reordered by an edit cannot move an answer onto another
question. The score is computed once on submit, never incremented per tap.

Grading is practice-first and happens on the device. Anyone who can read
`questions/{id}` can read `correctAnswer`; hiding it requires server-side grading.

## Per-user persistence

### Resumable progress: `users/{uid}/progress/{quizId}`

```json
{
  "quizId": "math_basics",
  "quizVersion": 1,
  "totalQuestions": 10,
  "maxScore": 100,
  "answers": {
    "<questionId>": {
      "questionId": "<questionId>",
      "selectedIndex": 2,
      "selectedText": "30",
      "answeredAtMs": 1729400000000,
      "timeSpentMs": 0
    }
  },
  "nextQuestionIndex": 3,
  "state": "IN_PROGRESS",
  "startedAtMs": 1729399000000,
  "updatedAtMs": 1729400000000
}
```

The snapshot is rewritten on every answer, so one write can never clobber an earlier
answer. `state` is `IN_PROGRESS` or `SUBMITTED`. Keeping the submitted snapshot lets a
second device (or a reinstall) learn that the run was finished.

### Attempt: `users/{uid}/attempts/{attemptId}`

```json
{
  "attemptId": "<uid>-<quizId>-<submittedAtMs>",
  "quizId": "math_basics",
  "quizTitle": "Basic Mathematics",
  "subjectId": "mathematics",
  "quizVersion": 1,
  "totalQuestions": 10,
  "correctCount": 7,
  "score": 70,
  "maxScore": 100,
  "selections": { "<questionId>": 2 },
  "timeSpentSeconds": 184,
  "startedAtMs": 1729399000000,
  "submittedAtMs": 1729399184000
}
```

Attempts are immutable. Best score, average score, recent activity and the result screen
are all derived from these documents; the score is not stored on the resume document.

## Offline mirror and outbox

Room tables mirror subjects, quiz listings, resumable state, attempts and an `outbox`
queue (schema version 3, exported under `app/schemas/`).

- Every `recordAnswer`, `submitAttempt` and `resetResume` writes Room and the outbox in one
  transaction.
- An outbox row is keyed `kind|uid|docId`, so enqueueing progress for the same quiz again
  replaces the earlier payload instead of growing the queue.
- `createdAtMs` is forced to increase per user: `max(now, newest + 1)`. Without this, a
  submit and the reset that follows it can share a millisecond and be delivered out of
  order, resurrecting a submitted run remotely.
- `OutboxSync.flush` delivers in timestamp order, 20 at a time, up to 10 batches, with a
  connected-network constraint and exponential WorkManager backoff.
- Delivery semantics: progress is a merge write; a reset is a delete; an attempt is
  create-only, and an already existing attempt document is treated as delivered.
- Firestore `UNAVAILABLE`, `DEADLINE_EXCEEDED`, `INTERNAL`, `UNKNOWN`, `ABORTED`,
  `CANCELLED`, `RESOURCE_EXHAUSTED` and `UNAUTHENTICATED` are retried. Other failures are
  treated as permanent: the entry is dropped after logging, because retrying a rejected
  payload forever would only hide the error. The Room mirror keeps the user's data.

The Firestore wire format is built from the same functions on both the direct and outbox
paths, keeping integer fields (`score`, `maxScore`, indices) as integers.

## Security rules

`firestore.rules` enforces:

- `admins/{uid}`: only admins can read; nobody can write from a client.
- Subjects, quizzes, questions: read for any signed-in user; write only for admins.
- `users/{uid}`: owner-only profile with a create/update field allowlist. `isAdmin` and
  `role` cannot be written; profile edits cannot change `uid` or `createdAt`.
- `users/{uid}/progress/{quizId}`: owner-only read/write/delete.
- `users/{uid}/attempts/{attemptId}`: owner-only read and create; update and delete are
  denied. Creation requires an integer `score` with `0 <= score <= maxScore` and
  `maxScore > 0`.
- Legacy paths are unused by the current client. User-owned legacy paths
  (`quiz_progress`, `quiz_attempts`) are readable by their owner and write-denied; legacy
  content paths (`quizzes/{id}/questions`, `shared_quizzes`) remain readable and
  admin-writable so old installs keep working.

## Tests

`app/src/test` runs on the JVM:

- `AttemptGradingTest` — all-correct, partial, unanswered, id-based matching, whitespace,
  unrelated answers, empty quiz.
- `ProgressModelTest` — percentage clamping, resume index clamping, unknown state,
  numeric wire format.
- `OutboxOrderingTest` — first write, same-millisecond ordering, backwards clock,
  submit-then-reset sequence.

Instrumented tests are Hilt-instrumented but currently only assert the package name. Run
them with `./gradlew :app:connectedDebugAndroidTest` on a device.

## Limitations and next steps

- Server-side grading (Cloud Functions or App Check + callable) if answers must be hidden.
- More question types, image rendering and question reordering (which should then specify
  an explicit order field rather than relying on `createdAt`).
- Leaderboards and analytics derived from the immutable attempts collection.
- Conflict policy for a run taken on two devices at the same time; the last mirror write
  currently wins.
