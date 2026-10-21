# PrayasNow

PrayasNow is an offline-first Android quiz app for practising NCERT-style
multiple-choice questions. Students sign in, browse subjects and published quizzes,
answer one question at a time with immediate feedback, resume an interrupted quiz, and
review a scored result. Admins author subjects, quizzes and questions from inside the
app.

The project is a working reference app, not a store-ready product: the application id is
still the placeholder `com.example.prayasnow`, so a release needs a new id and a matching
Firebase app.

## Features

- Email/password and Google sign-in, password reset, and session restore that works
  without a network.
- Subject list, published quiz list, and per-quiz best and last score.
- One-question-at-a-time flow with optional time limit, immediate correct/incorrect
  feedback, explanations, and resume after leaving.
- Automatic submit when the timer runs out, then a result screen with points, correct
  count, time spent and a full answer review. Retrying starts clean.
- Home and Profile statistics derived from real attempt history.
- Admin panel for subjects, quizzes and questions, including soft deactivation.
- Firestore as the source of truth, a Room mirror for offline content and history, and a
  WorkManager outbox that replays local writes when connectivity returns.
- Material 3 light/dark themes, edge-to-edge layout, and externalized UI strings.

## Architecture

```
Compose screens
     │  collect StateFlow
ViewModels (Hilt)
     │
Repositories
  ├── AuthRepository ............ Firebase Auth + users/{uid}, admins/{uid}
  ├── QuizRepository ............ content reads + Room content cache
  ├── FirebaseQuizDataRepository  admin writes (batched)
  └── UserProgressRepository .... progress/attempt reads and writes
           │
     Room mirror ── OutboxSync ── WorkManager ── Firestore
```

Screens do not touch Firestore or Room directly. Every read that reaches Firestore is
copied into Room, and every per-user write is stored in Room plus the outbox inside one
transaction. That is what lets the taking and result screens stay correct with no
connection.

Question content is cached for five minutes; subjects and quiz listings are cached until
the next successful online read. User progress and attempts are refreshed from Firestore
when it is reachable and served from the mirror when it is not.

## Data model at a glance

| Location | Purpose |
| --- | --- |
| `subjects/{subjectId}` | Subject name, icon, colour, sort order, active flag |
| `quizzes/{quizId}` | Title, subject, difficulty, `timeLimit` in minutes, publish flags, `questionIds` |
| `questions/{questionId}` | One question with options, `correctAnswer`, points, explanation, `quizId` |
| `users/{uid}` | Identity fields only (`email`, `displayName`, `photoUrl`, …) |
| `users/{uid}/progress/{quizId}` | Resumable run: answers, current index, state, start time |
| `users/{uid}/attempts/{attemptId}` | Immutable submitted result |
| `admins/{uid}` | Existence grants admin access; clients cannot write it |

`questions` is top-level, not a subcollection of a quiz. The quiz's `questionIds` array
and each question's `quizId` are written together in one batch. `totalQuestions` on the
quiz is a legacy display field; listings count `questionIds`.

See [QUIZ_SYSTEM.md](QUIZ_SYSTEM.md) for field-by-field details, grading rules, the outbox
contract and the security model.

## Project layout

```
app/src/main/java/com/example/prayasnow/
├── data/         entities, Room cache, attempt grading, Firestore wire formats
├── repository/   auth, content reads, admin writes, per-user progress
├── sync/         outbox + WorkManager worker
├── viewmodel/    one ViewModel per screen
├── ui/
│   ├── navigation/
│   ├── screens/
│   └── theme/
├── di/           Hilt module
└── MainActivity.kt
```

## Setup

### Requirements

- Android Studio with Android SDK 34, JDK 17
- A Firebase project with Authentication and Cloud Firestore enabled
- Firebase CLI for deploying rules and indexes
- Node.js only if you use the seed script

### 1. Create the Firebase app

Add an Android app with the package name `com.example.prayasnow` (or your replacement id)
and download `google-services.json` into `app/`.

The Google sign-in id token is requested with the `default_web_client_id` resource that
the Google services plugin generates from `google-services.json`. No OAuth client id
belongs in source.

### 2. Enable sign-in

In Firebase Authentication, enable Email/Password and Google. Add your debug and release
SHA-1/SHA-256 fingerprints to the Android app settings, otherwise Google sign-in fails.

### 3. Deploy rules and indexes

```bash
firebase login
firebase use <your-project-id>
firebase deploy --only firestore
```

`firestore.rules` and `firestore.indexes.json` are the source of truth. Both need to be
deployed; without the composite indexes the question, subject and latest-attempt queries
fail with `FAILED_PRECONDITION`.

### 4. Create the first admin

Create a document `admins/{uid}` in the Firestore console, where `{uid}` is the Firebase
UID of the account that should author content. Access is the existence of that document;
no field on `users/{uid}` can grant it, and clients cannot create it.

### 5. Seed test content

```bash
npm install firebase-admin
node scripts/seed_quiz_data.js /path/to/serviceAccountKey.json
# optional: ADMIN_UID=<firebase-uid> node scripts/seed_quiz_data.js ...
```

The script writes two subjects, two quizzes and twenty questions in the schema above. It
uses fixed document ids, so it can be re-run against a test project; it never touches
users, progress or attempts.

### 6. Build and install

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Tests

```bash
./gradlew :app:testDebugUnitTest        # JVM tests, no device required
./gradlew :app:assembleDebugAndroidTest # compiles the instrumentation APK
./gradlew :app:connectedDebugAndroidTest # requires a device or emulator
```

The JVM suite covers attempt grading (points, id matching, blank answers, whitespace),
progress model invariants (percentage, resume index, wire format) and outbox timestamp
ordering. The instrumented suite currently only checks the package name; the quiz loop is
verified manually.

## Security notes

- Admin status is an `admins/{uid}` document, never a writable user field.
- Content is readable by any signed-in user and writable only by admins.
- Profile updates are restricted to an allowlist of identity fields.
- Progress belongs to its owner. Attempts are create-only: they cannot be edited or
  deleted after submission.
- Grading is practice-first and happens on the device. The correct answer is present in
  the question document, so a determined user can read it. Do not use this design for
  high-stakes assessment without server-side grading.

## Known limitations

- Single-choice questions only; `imageUrl` is stored but not rendered.
- No leaderboard, analytics, notifications or content pagination.
- UI strings are externalized but only English is translated.
- Legacy paths (`users/{uid}/quiz_progress`, `quiz_attempts`, `quizzes/{id}/questions`,
  `shared_quizzes`) are unused by the current client. The user-owned legacy paths are
  write-denied; the content legacy paths remain readable and admin-writable so old
  installs keep working.
- The outbox drops a write after repeated permanent-style failures; the local mirror keeps
  the data, but Firestore can diverge until the next successful write.
