# Release guide

Everything that has to happen between "the app works on my device" and "this build is on
Google Play". Work top to bottom; the last section is the upload itself.

## 1. Final package name

The project currently builds as `com.example.prayasnow`, which Play will not accept. Pick
the real id (for example `com.shutterspeedlabs.prayasnow`) and change it in this order:

1. Firebase console → add an Android app with the new package name → download the new
   `google-services.json` → replace `app/google-services.json`.
2. `app/build.gradle.kts` → `applicationId` **and** `namespace`.
3. Move `app/src/main/java/com/example/prayasnow/` to the new package path and update the
   `package` declarations plus `app/src/androidTest` and `app/src/test`.
4. Re-run the instrumented suite (section 6) — the flows hardcode the component name
   `com.example.prayasnow/.MainActivity` in their shell launch and must be updated.

`versionCode` starts at 1 and only ever increases. Keep `versionName` as the label users
see (`1.0.0`).

## 2. Signing

`keystore.properties` and `keystore/*.jks` are gitignored; never commit them and never
lose them. The file the release build reads:

```properties
storeFile=keystore/<your-keystore>.jks
storePassword=<password>
keyAlias=<alias>
keyPassword=<password>
```

Generate one if it does not exist:

```bash
keytool -genkeypair -v -keystore keystore/prayasnow-release.jks -alias prayasnow \
  -keyalg RSA -keysize 2048 -validity 10000
```

Enrol the app in **Play App Signing** and upload this key as the upload key, or keep it as
the signing key only if you accept that losing it means losing the app listing. Record the
SHA-256 of the signing key and add it to the Firebase Android app — Google sign-in fails
without it.

## 3. Deploy Firestore rules and indexes

This is a release blocker, not a nicety: with the previous rules live, content sync, the
admin panel and **account deletion** are all denied, and Play rejects apps whose account
deletion does not work.

```bash
firebase login
firebase use <your-project-id>
firebase deploy --only firestore:rules,firestore:indexes
```

Then prove it from the device:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=me.shutterspeedlabs.prayasnow.FirestoreRulesTest
```

`FirestoreRulesTest` reads the *deployed* rules, not the file in the repo, and lists every
path the client needs that the project still denies.

## 4. Content and the first admin

1. Sign in with the account that should author content and copy its Firebase UID from
   Authentication → Users.
2. Firestore console → create document `admins/<that-uid>` with any field, e.g.
   `createdAt`. Nothing in the app can create this document.
3. Re-open the app → Profile → Admin panel → **Publish starter content** to push the
   bundled Class 6–10 and competitive packs into Firestore. From then on every install
   syncs the catalogue instead of relying on its bundled copy.
4. Import further packs with **Import content pack**, or from a machine with a service
   account: `node scripts/seed_content.js <key.json> --pack <file.json>`.

Keep editing content in Firestore: the app replaces its local catalogue on each successful
sync, so an unpublished or deactivated test disappears for students on their next launch.

## 5. Store listing and legal

- **Privacy policy** — `docs/privacy-policy.html` is the publishable copy of the same text
  the app shows in Profile → Privacy policy. Host it at a stable public URL and use that
  URL in both Play Console fields (Store listing → Privacy policy, and App contents →
  Privacy policy). If you change one, change the other; `strings.xml` holds the in-app
  text.
- **Account deletion** — Play asks how users delete their account. Answer *In app*, with
  the path *Profile → Delete account*, and keep the deletion URL pointing at the same
  privacy policy, which describes it. Deletion is immediate and removes the profile,
  sessions, attempts, bookmarks, the queued offline writes and the Firebase Auth user.
- **Data safety** — declare the following (matches what the code actually does):
  | Question | Answer |
  | --- | --- |
  | Collect or share data | Collect |
  | Account info: name, email address | Yes — used to sign in and personalise the app |
  | App activity: quiz answers, scores, saved questions | Yes — used to show progress |
  | Device or other IDs: Firebase installation ID | Yes — diagnostics |
  | Location, contacts, camera, microphone, files | No |
  | Encryption in transit | Yes (TLS via Firebase) |
  | Users can request deletion | Yes — in-app account deletion |
  | Used for advertising / personalise ads | No |
  | Declare ad-supported | No |
- **Target audience and content rating** — the catalogue starts at Class 6, so some users
  will be under 13. Select the age band honestly in the content rating questionnaire.
  Because there are no ads, no in-app purchases and no social features, the Play Families
  obligations reduce to the data-safety answers above plus a policy that says children
  under 13 use the app with a parent's or teacher's consent (already in the policy).
- **Categories**: Education. **Short description** should lead with the range: practice
  from Class 6 to civil services, all objective, with solutions and analysis.
- Screenshots: the instrumented flows write a PNG per screen to
  `/sdcard/Android/data/<applicationId>/files/e2e/` — pull them and crop for the listing.

## 6. Verification before upload

```bash
./gradlew :app:testDebugUnitTest            # JVM: grading, content packs, outbox ordering
./gradlew :app:lint                          # Android lint, fix anything new
./gradlew :app:connectedDebugAndroidTest     # all device flows incl. rules check
```

All five instrumented flows must be green on a physical device, and the run must include
one full pass while the device is **offline** after content has loaded once: answer,
submit, review, then reconnect and confirm the attempt reaches Firestore.

Manual spot checks that the flows cannot make for you:

- Rotate the device mid-test and confirm the answer and position survive.
- Kill the app mid-test, reopen, and Resume from the test page.
- Sign out with a queued outbox entry, sign back in, and confirm it still syncs.
- Delete the account and confirm the login screen shows the deletion confirmation.

## 7. Build and upload

```bash
./gradlew clean :app:bundleRelease
ls app/build/outputs/bundle/release/app-release.aab
```

Check the bundle really is signed and minified as intended:

```bash
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs \
  app/build/outputs/bundle/release/app-release.aab
```

`targetSdk` is 36 and `minSdk` is 26, so the app reaches Android 8.0 and above. Upload the
`.aab` to a closed track first, opt a few testers in, and only then promote to production.

## Current release blockers

1. **Firestore rules and indexes are not deployed to the project.** Until they are,
   `FirestoreRulesTest` and `AccountLifecycleTest` fail on device: the deployed rules deny
   reading `exams`/`tests`/`questions` and reading, writing or deleting the per-user
   `sessions`, `attempts` and `bookmarks` documents, so account deletion cannot complete.
   Section 3 is the fix.
2. **The application id is still the `com.example.prayasnow` placeholder** and the
   Firebase app is registered against it. Section 1.
3. **A public privacy policy URL has to exist.** The text is ready in
   `docs/privacy-policy.html`; it needs hosting. Section 5.
