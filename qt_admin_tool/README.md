# PrayasNow Qt Admin Tool

Desktop (Qt / PyQt6) companion for authoring and uploading PrayasNow questions to
Firestore, compatible with the Android app's data model and security rules.

## Prerequisites
- Python 3.8+
- `pip install PyQt6 requests`  (PyQt6 is already installed in this environment)

## Run
```
python qt_admin_tool/main.py
```

## What it does
1. **Firebase Authentication** — sign in / create account with email + password via
   the Firebase Auth REST API. The ID token is then used for every Firestore call,
   so the tool is subject to the same `firestore.rules` as the Android app
   (writes to `exams`, `tests`, `questions` require `admins/{uid}` to exist).
2. **Question bank** — fetch all questions from Firestore, search/filter, delete,
   and double-click to edit.
3. **Editor** — create or edit a single question with every field the Android app
   supports (options, correct index, points, topic, difficulty, imageUrl,
   reference, Hindi copy, active flag). Validates before upload.
4. **Bulk JSON import** — paste or load a JSON content pack (full `exams >
   tests > questions` shape, a `questions` wrapper, or a bare questions array).
   Validates that every question id is unique and that each question passes the
   same rules as the editor, reports all errors, then uploads questions → tests →
   exams to Firestore.

## Firebase config
Pre-filled from `app/google-services.json`:
- Project: `prayasnow-app-c8a0b`
- API key: embedded in the tool

Sign in with an account that has an `admins/{uid}` document in Firestore; without
it, all write/delete calls are rejected by security rules (403).
