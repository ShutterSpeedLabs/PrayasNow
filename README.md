# PrayasNow

![CI](https://github.com/ShutterSpeedLabs/PrayasNow/actions/workflows/ci.yml/badge.svg)

PrayasNow is an offline-first Android test-series and quiz app for objective questions
from Class 6 up to civil-services preparation. Students sign in, pick an exam, take a
test in exam mode or practice mode, resume an interrupted run, review a scored result
with section and topic analysis and worked solutions, save questions for revision, and
track their history. Admins author exams, tests and questions from inside the app, or
import a whole content pack as JSON.

Every question is multiple choice. The app is free and shows no advertising.

## Features

- Email/password and Google sign-in, password reset, and session restore that works with
  no network.
- Exam → test → question catalogue covering school grades and competitive exams, grouped
  and searchable, with per-test best score and attempt count.
- **Exam mode**: countdown, question palette, mark for review, no feedback until submit,
  and negative marking applied on submit.
- **Practice mode**: instant correct/incorrect feedback with the explanation, answers can
  be changed, no penalty.
- Resumable sessions: leaving mid-test keeps every answer, and the test detail screen
  offers Resume or Start over. The countdown is monotonic, so a device clock change cannot
  speed it up or slow it down.
- Offline downloads: any test can be downloaded from its detail screen, so it opens and
  grades with no connection — including tests never opened while online.
- Result screen with score ring, correct/incorrect/unattempted counts, section
  performance and time, weakest-to-strongest topic analysis, difficulty-wise accuracy, a
  time-per-question chart, a comparison against the previous attempt, all-India rank and
  percentile for the test, and full solutions with saved-question toggles.
- History, saved questions, profile statistics, in-app privacy policy, and in-app account
  deletion that clears the account and all of its data.
- Admin panel: author exams, tests and questions, publish the starter bank, import a JSON
  content pack, soft-delete content.
- Firestore as the source of truth, a Room mirror for offline content and history, and a
  WorkManager outbox that replays local writes when connectivity returns.
- Material 3 light/dark themes, edge-to-edge layout, and every student-facing UI string
  externalized. Hindi content fields are carried through the model and cache, so a locale
  switch is a display change rather than a data migration.

## Architecture

```
Compose screens
     │  collect StateFlow
ViewModels (Hilt)
     │
Repositories
  ├── AuthRepository ............ Firebase Auth + users/{uid} + admins/{uid}
  ├── ContentRepository ......... exams/tests/questions: Room-first reads, admin writes
  └── AttemptRepository ......... sessions, attempts, bookmarks, statistics
           │
     Room mirror ── OutboxSync (WorkManager) ── Firestore
```

Screens never touch Firestore or Room directly. Every read that reaches Firestore is
copied into Room, and every per-user write lands in Room plus the outbox inside one
transaction — that is what keeps the taking and result screens correct with no connection.
Reads that go to Firestore are bounded by a 10-second deadline, so a wedged request
degrades to the local mirror instead of hanging a screen on a spinner.

## Data model at a glance

| Location | Purpose |
| --- | --- |
| `exams/{examId}` | Exam metadata, category, ordering, active flag |
| `tests/{testId}` | One paper: parent exam, type, duration, negative marking, sections |
| `questions/{questionId}` | One MCQ: options, `correctOptionIndex`, explanation, points, topic, order |
| `users/{uid}` | Identity fields only |
| `users/{uid}/sessions/{testId}` | The one resumable run per test |
| `users/{uid}/attempts/{attemptId}` | Immutable submitted result with frozen question copies |
| `users/{uid}/bookmarks/{questionId}` | Saved question for revision |
| `admins/{uid}` | Existence grants admin access; no client can write it |

`questions` is top-level, not a subcollection of a test, and each question carries its
`testId` and `examId`. Field-by-field tables, grading rules, the outbox contract and the
security model are in [QUIZ_SYSTEM.md](QUIZ_SYSTEM.md).

## Project layout

```
app/src/main/java/app/shutterspeedlabs/prayasnow/
├── data/         domain models, Room cache and DAOs, grading, Firestore wire formats
├── repository/   auth, content, per-user attempts, bounded remote reads (Remote.kt)
├── sync/         outbox queue + WorkManager worker
├── viewmodel/    one ViewModel per screen
├── ui/
│   ├── navigation/  AppNavigation (auth gate) and MainScreen (tabs + graph)
│   ├── screens/     home, exams, exam/test detail, player, result, history,
│   │                bookmarks, profile, admin, privacy, login
│   ├── components/  shared cards, top bar, empty and loading states
│   └── theme/
└── MainActivity.kt
app/src/main/assets/      bundled starter content (JSON packs)
app/src/test/             JVM tests
app/src/androidTest/      instrumented flows, run on a device
scripts/seed_content.js   publish a content pack with a service account
```

## Setup

### Requirements

- Android Studio with the Android SDK 36 platform, JDK 17
- A Firebase project with Authentication and Cloud Firestore enabled
- Firebase CLI for deploying rules and indexes

### 1. Create the Firebase app

Add an Android app with your application id and download `google-services.json` into
`app/`. The current id is `app.shutterspeedlabs.prayasnow`, registered in the Firebase
project `prayasnow-app-c8a0b`;
[docs/RELEASE.md](docs/RELEASE.md) documents the one-place change before the first Play
upload.

Google sign-in uses the `default_web_client_id` resource the Google services plugin
generates from `google-services.json`, so no OAuth client id belongs in source.

### 2. Enable sign-in

In Firebase Authentication enable Email/Password and Google, and add your debug and
release SHA-1/SHA-256 fingerprints to the Android app settings — Google sign-in fails
without them.

### 3. Deploy rules and indexes

```bash
firebase login
firebase use <your-project-id>
firebase deploy --only firestore:rules,firestore:indexes
```

`firestore.rules` and `firestore.indexes.json` are the source of truth, and the deployed
copy is what matters: `FirestoreRulesTest` exercises every client path against the live
project and fails when the two have drifted. Without these rules content sync, admin
access and account deletion are all denied; without the `attempts` index the
latest-attempt lookup fails with `FAILED_PRECONDITION`.

### 4. Create the first admin

Create a document `admins/{uid}` in the Firestore console, where `{uid}` is the Firebase
UID of the account that should author content. Access is the existence of that document;
nothing on `users/{uid}` can grant it and no client can create it.

### 5. Publish content

A fresh install seeds itself from the bundled packs in `app/src/main/assets`, so the app
has content before Firestore does. To publish for real:

- Admin panel → **Publish starter content** pushes the bundled packs to Firestore, or
- Admin panel → **Import content pack** with a JSON file, or
- `node scripts/seed_content.js /path/to/serviceAccountKey.json [--pack file.json]`,
  setting `ADMIN_UID=<firebase uid>` to create the admin document in the same run.

Packs use stable document ids, so re-running updates instead of duplicating.

### 6. Build and install

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Tests

```bash
./gradlew :app:testDebugUnitTest          # JVM: grading, pack validation, outbox ordering
./gradlew :app:connectedDebugAndroidTest  # device: full user flows + live rules check
```

CI (`.github/workflows/ci.yml`) runs both on every branch and pull request:

| Job | What it proves |
| --- | --- |
| `unit` | Compiles, 178 JVM tests pass, lint has no errors. Includes `StringResourceParityTest`, which fails if a string is added to `values/` but not `values-hi/`. |
| `instrumented` | The 18 device flows pass on an emulator against the **Firebase emulators**, not production. A final step fails the build if any test was *skipped*, because a missing emulator bridge makes every test skip and report as OK. |

The instrumented job needs the Firebase emulators because the suite asserts it is not talking
to production before it creates accounts. `PyqBrowseFlowTest` needs a seeded emulator; it
reports a skip and passes when the catalogue has no PYQ pack, so a fresh runner stays green.

The JVM suite covers attempt grading (hundredths, negative marking, id-keyed answers,
unattempted counts), content-pack parsing and validation, and outbox timestamp ordering.

The instrumented suite drives the real app on a device and writes a screenshot per step to
`/sdcard/Android/data/<applicationId>/files/e2e/`:

| Test | Covers |
| --- | --- |
| `LoginFlowTest` | sign-up reaches Home; text fields are exposed to accessibility |
| `PracticeFlowTest` | browse → 10 practice answers → result tabs → bookmark → history → profile |
| `ExamModeFlowTest` | clock, mark for review, palette counts, submit guard, negative score |
| `AccountLifecycleTest` | sign up, sign out, sign in, delete account, deleted account rejected |
| `FirestoreRulesTest` | every client path against the deployed rules, plus denial checks |

On Xiaomi/MIUI hardware keep *Install via USB* enabled and the screen unlocked: the
installer dialog auto-denies after a few seconds, and background activity starts are
blocked — which the tests work around by launching the activity through the shell.

## Release

Signing, the package rename, privacy policy hosting, Play Data Safety answers and the
pre-upload checklist are in [docs/RELEASE.md](docs/RELEASE.md). `keystore.properties` and
`keystore/` are gitignored; signing material must never be committed.

## Security notes

- Admin status is an `admins/{uid}` document, never a writable user field.
- Content is readable by any signed-in user and writable only by admins.
- Profile writes are restricted to an allowlist of identity fields; `uid` and `createdAt`
  cannot be changed.
- Attempts cannot be updated after submission: a submitted score is a fixed record.
- Grading is practice-first and happens on the device. The correct option index is in the
  question document, so a determined user can read it. Do not use this design for
  high-stakes assessment without server-side grading.

## Known limitations

- Single-choice questions only.
- Per-question time is recorded, bucketed per section, and drawn as a chart; there is no
  per-question timing on the result's solutions list yet.
- Downloaded tests cache their questions, not their images. Images appear once the device
  has been online for that test at least once (Coil caches them on first view).
- No analytics. Notifications and reminders exist (Profile → Reminders, opt-in, on-device
  scheduling); there is no third-party SDK.
- Leaderboards and all-India rank are **not available on the free Spark plan**: the Cloud
  Functions that compute them need Blaze. The Result screen shows an on-device percentile
  over the student's own attempts on that test instead, labelled as such — never as an
  all-India rank, which would be a fabrication.
- Sharing a result exports a PNG card through the system share sheet (no storage
  permission needed). The card is laid out offscreen at a fixed size, so the exported image
  is identical on every device.
- A mistake notebook lists every question answered incorrectly, ranked by how often it went
  wrong, plus the weakest topics across all attempts. Any weak topic can be practised
  straight away as an untimed practice run. All of it is derived on the device from the
  attempt history, so it works offline and needs no new Firestore collection.
- Spaced repetition over saved questions and past mistakes, scheduled on the device with a
  simplified SM-2. Cards come back just before they would be forgotten; the schedule never
  leaves the phone.
- Difficulty-adaptive practice: the level is chosen from the student's own measured accuracy,
  so a mastered level is promoted rather than repeated.
- **Offline search** across every question, topic and chapter. The index is built on the device,
  so search works with no connection — including in Hindi.
- **Syllabus coverage** per exam: which topics the student has met, with untouched topics
  surfaced first.
- English and Hindi UI; the in-app language switch (Profile) drives every screen's
  strings.
- Legacy paths (`users/{uid}/progress`, `quiz_progress`, `quiz_attempts`,
  `quizzes/{id}/questions`, `shared_quizzes`) are unused by the current client. The
  user-owned legacy paths are readable by their owner and write-denied; the content legacy
  paths stay readable and admin-writable so old installs keep working.
- The outbox drops a write after repeated permanent failures; the local mirror keeps the
  data, but Firestore can diverge until the next successful write.
- Two devices editing the same resumable session merge per question: the later edit of
  each question wins and disjoint answers combine (commutative merge, see
  `SessionMerge.kt`).
