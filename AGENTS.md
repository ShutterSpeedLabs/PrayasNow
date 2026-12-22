# Project memory — PrayasNow

Persistent notes that apply to every session. Read this first.

## Hard rules

1. **Every feature ships with tests.** A feature without a test is not done. If a feature
   is missing test cases, add them in the same change — do not defer to "later".
   - Pure logic → JVM unit test in `app/src/test/`.
   - Anything touching Room, Firestore or the UI → instrumented test in `app/src/androidTest/`.
   - A bug fix gets a regression test that fails before the fix.
2. **Room schema changes need real migrations.** Never rely on
   `fallbackToDestructiveMigration()` as the primary path — it wipes the outbox, and the
   outbox is the product. The fallback stays as a last resort only.
3. **Offline-first is non-negotiable.** Reads go Room-first with a bounded Firestore
   refresh. Per-user writes land in Room + outbox inside one transaction.
4. **Every new Firestore collection needs a rule and a negative test** in
   `FirestoreRulesTest`.
5. **All student-facing strings exist in EN and HI.** `values/` and `values-hi/` must stay
   equal in count.
6. **No video solutions.** Explicitly out of scope.

## Environment facts

- Project: `prayasnow-app-c8a0b` (default in `.firebaserc`), staging alias `prayasnow-app`.
- Package/applicationId: `app.shutterspeedlabs.prayasnow` (docs still say
  `me.shutterspeedlabs.prayasnow` in places — the docs are wrong, not the code).
- Firebase CLI: `./node_modules/.bin/firebase`, logged in as `shutterspeedlabs@gmail.com`.
- **Project is on Spark (free) plan.** Cloud Functions cannot deploy. Rank/leaderboards
  are computed on-device instead.
- Firestore free quota: **20,000 writes/day**, 50,000 reads/day. The PYQ import is paced
  against this — see `docs/PYQ_PUBLISHING.md`.
- Device: Xiaomi M2101K7AI (Redmi Note 10, Android 12), serial `29e5206`. MIUI blocks
  installs non-deterministically; retry `adb install -r -t` up to ~5 times. Play Protect
  dialogs auto-deny. `com.threedcam.*` must stay uninstalled — it steals foreground focus.
- Instrumented tests need the emulator bridged:
  `adb -s 29e5206 reverse tcp:9099 tcp:9099` and `tcp:8080 tcp:8080`. Without it,
  `E2eSupport.requireEmulatorBridge()` silently skips every test — always check the XML
  for `skipped: N`.
- Run instrumentation without Gradle's installer:
  `adb shell am instrument -w -r app.shutterspeedlabs.prayasnow.test/app.shutterspeedlabs.prayasnow.HiltTestRunner`
  (runner class is `HiltTestRunner`).
- `./gradlew :app:connectedDebugAndroidTest` uninstalls both APKs afterwards.
- Catalogue sync gate persists 6h; after seeding emulator content run
  `adb shell pm clear app.shutterspeedlabs.prayasnow`.

## Website (PrayasNow web app)

- Source code: `website/` in this repo (Express API + vanilla JS SPA in `public/`).
- Persistent staging/deploy copy: `/run/media/kisna/AutoData/codes/AndroidProjects/TestWebsite`
  (survives reboot; do not use `/tmp/opencode/prayasnow-website` any more).
- Secrets live only in `TestWebsite/.env` (Firebase web config, Admin SDK key, MySQL,
  `API_BASE`, `CORS_ORIGIN`). Never commit it.
- Only touch `website/` or `TestWebsite/` when the task is about the website; they are
  independent of the Android app. Sync changed files from `website/` to `TestWebsite/`
  before deploying.
- Live site: https://prayasnow.shutterspeedlabs.com (Hostinger). Local test:
  `cd TestWebsite && PORT=3210 API_BASE=http://localhost:3210 node src/server.js`
  (port 3000 is already taken on this machine).
- Deploy: upload changed files to the Hostinger app root
  (`~/domains/shutterspeedlabs.com/prayasnow/hbuilds/current/nodejs`) and run
  `bash ~/restart-prayasnow.sh` over SSH. Never overwrite the live `.htaccess`
  (it holds the Firebase/DB secrets). Full steps in `website/DEPLOY.md`.

## Release state

- Keystore: `keystore/prayasnow-release.jks`, alias `prayasnow`. Present and valid.
- `isMinifyEnabled = false` — deliberate. `docs/RELEASE.md` must not claim otherwise.
- `bundle { language { enableSplit = false } }` is set: the in-app Hindi switch needs
  values-hi/ in the AAB, and an English-device student would otherwise get English.
- CI: `.github/workflows/ci.yml` (GitHub Actions). Two jobs on every branch and PR:
  `unit` (testDebugUnitTest + lintDebug + assembleDebug) and `instrumented` (emulator +
  Firebase emulators + connectedDebugAndroidTest, with a skipped-test guard).
- The instrumented suite talks to the Firebase emulators, never production. If the bridge is
  missing every test skips and reports OK, so `scripts/check_no_skipped_tests.py` fails the
  build on any skip. Never remove that guard.