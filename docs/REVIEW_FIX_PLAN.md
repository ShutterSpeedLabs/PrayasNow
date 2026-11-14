# PrayasNow — code-review fix plan (executor-ready)

This document turns the full code review into **ordered, self-contained tasks** that an
executing agent (including a smaller model) can carry out without design decisions.
Every task states its goal, the exact files, where to find the code (ANCHOR strings),
what to change, what NOT to change, and how to verify.

Foundational facts verified against this tree (2026-11):

- App package/namespace: `me.shutterspeedlabs.prayasnow` (Firebase project `prayasnow-app-c8a0b`).
- Kotlin 1.9.24, AGP 8.9.2, Compose BOM `2024.02.00` (Compose UI **1.6.1**), Room 2.6.1
  (schema version 8), Hilt 2.51.1, Work 2.9.1, Coil 2.4.0, Firestore/Auth BoM 32.7.0.
- In Compose 1.6.1 `stringResource()` resolves text from **`LocalContext`'s resources**
  (bytecode-verified: `resources()` reads `LocalConfiguration` only for recomposition,
  then calls `LocalContext.current.resources`). `hiltViewModel()` reads only
  `LocalViewModelStoreOwner` — never `LocalContext`. This is the basis of task T1.2.
- The outbox entry id format is `"$KIND|$uid|$docId"`; `ATTEMPT` entries use the
  attempt id as `docId`; `SESSION`/`SESSION_RESET` use the test id (OutboxSync.kt).
- The Firestore wire field for the correct option is `"correctOptionIndex"`
  (ContentMapping.kt), matching `scripts/seed_content.js`.
- `NetworkState.isOnline` is an existing public property (NetworkState.kt).
- `AttemptQuestion` already has `latexFormula` / `formulaDisplay` fields (Attempt.kt).
- Room DB name is `"prayasnow"`; schema v8 is the current exported schema.

---

## A. How to use this document (READ FIRST — applies to every task)

You are the **executor**. You do not redesign anything. You apply the edits exactly as
described and verify them.

### A.1 Hard rules (violating any of these means STOP)

1. **Execute tasks strictly in the order given.** Phases (P0 → P6), then task numbers.
2. **One task = one commit.** Commit message format:
   `fix(<task-id>): <short summary>` — e.g. `fix(T1.1): point the instrumentation runner at the real HiltTestRunner class`.
   Stage only the files the task touched: `git add <explicit files>` — never `git add -A` / `git add .`.
3. **ANCHOR discipline.** Every edit names an ANCHOR: an exact string that must exist in
   the target file. If the ANCHOR is not found (or is found more than once where the task
   says "unique"), **STOP that task**: log it, commit nothing, and report. Never "search
   around" and edit something similar-looking.
4. **STOP when verification fails.** Run the task's verification command. If it fails,
   revert that task's changes (`git checkout -- <files>`, or `git stash`) and report.
   Do not continue to the next task with a broken tree.
5. **Do NOT touch, ever** (except inside a task that explicitly says so):
   - version catalogs (`gradle/libs.versions.toml`), `app/build.gradle.kts` plugin block,
     `settings.gradle.kts`, root `build.gradle.kts`
   - package names / applicationId / `google-services.json` / keystore files
   - `firestore.rules` and `functions/` (only task T1.13 may touch them, and T1.13 is
     FLAGGED — skipped unless the user approves)
   - ProGuard/R8 rules and `isMinifyEnabled`
   - existing Room migrations other than the exact lines a task tells you to change
   - `app/src/main/res/values/strings.xml` existing keys (only additions where a task says so)
6. **Format and style:** match the file's existing style (2-space indents, trailing
   commas, sentence-case comments). Do not reformat unrelated lines, do not run
   project-wide formatters, do not reorder imports beyond what a task says.
7. **Keep edits minimal.** If you believe a task is wrong, do not improvise a fix — STOP
   and report the task id and what looks wrong.

### A.2 Environment facts the executor must rely on

- Build: `./gradlew :app:assembleDebug` — unit tests: `./gradlew :app:testDebugUnitTest`.
- Kotlin-only syntax check: `./gradlew :app:compileDebugKotlin`.
- Full builds can take minutes; per-task verification uses the cheapest sufficient
  command listed in the task. A task that says "verify: build" means `assembleDebug`.
- Never launch emulators. Instrumented tests are never run by any task in this plan.
- Repo state: all tasks assume the repo is clean (`git status` empty) before starting.

### A.3 Progress log (create in T0.1)

Create `docs/review-fix-log.md` with this template, then append one line per task:

```markdown
# Review fix log

| Task | Date | Commit | Result | Notes |
|------|------|--------|--------|-------|
```

After every task, append a row: task id, date, short commit hash, `DONE` / `SKIPPED (FLAGGED)` /
`STOPPED`, and one line of notes (e.g. "anchors matched", "verification failed: <msg>").

### A.4 Task numbering

- `T0.x` baseline, `T1.x` blockers/data-loss, `T2.x` correctness, `T3.x` UI &
  localization, `T4.x` cleanup, `T5.x` performance, `T6.x` tests.
- Tasks marked **FLAGGED** are skipped by default: log `SKIPPED (FLAGGED)`, commit
  nothing, continue with the next task. They are executed only if the user approves.

---

## P0 — Baseline

### T0.1 — Record the baseline and create the log

**Files:** new `docs/review-fix-log.md` (template from §A.3); no source files.

1. Create the log file exactly as in §A.3.
2. Run `./gradlew :app:assembleDebug :app:testDebugUnitTest` once and record the result
   in the log's Notes column of a `T0.1` row (`build OK, N unit tests passing` — copy the
   actual numbers from the output).
3. Commit: `fix(T0.1): add review-fix log and record baseline build`.
   Stage only `docs/review-fix-log.md`.

**Do NOT** fix anything that fails here. If the baseline build or tests fail, STOP and
report — the whole plan assumes a green baseline.

---

## P1 — Blockers and data-loss bugs

### T1.1 — Fix the instrumentation runner id (wrong package)

**Bug:** `app/build.gradle.kts` points `testInstrumentationRunner` at
`in.shutterspeedlabs.prayasnow.HiltTestRunner`, but the class lives at
`app/src/androidTest/java/me/shutterspeedlabs/prayasnow/HiltTestRunner.kt` in package
`me.shutterspeedlabs.prayasnow`. Every instrumented run fails with "Class not found".

**File 1: `app/build.gradle.kts`**

- ANCHOR (unique): `testInstrumentationRunner = "in.shutterspeedlabs.prayasnow.HiltTestRunner"`
- Before:
  ```kotlin
  testInstrumentationRunner = "in.shutterspeedlabs.prayasnow.HiltTestRunner"
  ```
- After:
  ```kotlin
  testInstrumentationRunner = "me.shutterspeedlabs.prayasnow.HiltTestRunner"
  ```

**File 2: `docs/RELEASE.md`** — the same wrong class path appears in the verification
command of the rename section.

- ANCHOR (unique):
  `-Pandroid.testInstrumentationRunnerArguments.class=com.example.prayasnow.FirestoreRulesTest`
- Replace `com.example.prayasnow.FirestoreRulesTest` with
  `me.shutterspeedlabs.prayasnow.FirestoreRulesTest` on that line. Change nothing else
  in the line.

**Do NOT** touch `applicationId`, `namespace`, or any other `build.gradle.kts` line.

**Verify:** `grep -n "testInstrumentationRunner" app/build.gradle.kts` shows
`me.shutterspeedlabs.prayasnow.HiltTestRunner`; `grep -n "com.example" docs/RELEASE.md`
returns no match. Commit: `fix(T1.1): point the instrumentation runner at the real HiltTestRunner class`.

### T1.2 — Make in-app language switching actually switch strings (LocalContext)

**Bug:** The app overrides `LocalConfiguration` only, but in Compose 1.6.1
`stringResource()` reads `LocalContext.current.resources`, so Hindi strings never show.
The current comment in MainActivity claims a `LocalContext` override breaks
`hiltViewModel()` — bytecode-verified false: `hiltViewModel()` only reads
`LocalViewModelStoreOwner`, and both ViewModel/launcher are resolved **before** the
provider. No code casts `LocalContext.current` to an Activity (grep verified).

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/MainActivity.kt`**

Edit 1 — add the import.

- ANCHOR (unique): `import androidx.compose.ui.platform.LocalConfiguration`
- After that line, add:
  ```kotlin
  import androidx.compose.ui.platform.LocalContext
  ```

Edit 2 — replace the provider block.

- ANCHOR (unique, the full block from the comment through the provider open):
  ```kotlin
            // Only override LocalConfiguration (layout direction), not LocalContext.
            // Overriding LocalContext with a ConfigurationContext breaks HiltViewModel
            // because it expects a real Activity context.
            val localizedConfiguration = remember(language) {
                Configuration(resources.configuration).also {
                    it.setLocale(Locale(language.tag))
                }
            }
            CompositionLocalProvider(
                LocalConfiguration provides localizedConfiguration,
                LocalAppLanguage provides language
            ) {
  ```
- After:
  ```kotlin
            // stringResource() reads LocalContext.current.resources (Compose 1.6.1
            // bytecode), so only a LocalContext override switches strings. The
            // Configuration override stays for layout direction. hiltViewModel() reads
            // LocalViewModelStoreOwner, not LocalContext, and both the ViewModel and the
            // launcher are resolved above, so a ConfigurationContext is safe here.
            val localizedConfiguration = remember(language) {
                Configuration(resources.configuration).also {
                    it.setLocale(Locale(language.tag))
                }
            }
            val localizedContext = remember(language) {
                createConfigurationContext(
                    Configuration(resources.configuration).also {
                        it.setLocale(Locale(language.tag))
                    }
                )
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalAppLanguage provides language
            ) {
  ```

**Do NOT** move `hiltViewModel()` or `rememberLauncherForActivityResult` below the
provider; do not change `LocalAppLanguage`; do not delete the `LocalConfiguration`
override.

**Verify:** `./gradlew :app:compileDebugKotlin` passes. Manual (no emulator needed if
user tests): Profile → language change updates visible strings on the next screen.

Commit: `fix(T1.2): provide a localized LocalContext so stringResource follows the app language`.

### T1.3 — Split AuthState busy state so mid-session saves stop flashing a full-screen loader

**Bug:** `AuthState.isLoading` is both "initial session restore" and "any auth call in
flight" (sign-in, password reset, profile update). `AppNavigation` gates the whole UI on
`isLoading` (AppNavigation.kt line 70), so saving a profile mid-session blanks the app
with a full-screen spinner, and the login screen loses its own state.

**Design:** add `isBusy` for in-flight auth work; `isLoading` keeps meaning
"restoring the Firebase session" (and the sign-out reset). The AppNavigation gate is
left untouched; LoginScreen derives its spinner from `isLoading || isBusy` via the
existing local val.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AuthViewModel.kt`**

Edit 1 — add the field.

- ANCHOR (unique):
  ```kotlin
  data class AuthState(
      val isLoading: Boolean = true,
  ```
- After:
  ```kotlin
  data class AuthState(
      val isLoading: Boolean = true,
      // True while an auth call is in flight (sign-in, reset, profile save). Kept
      // separate from isLoading so the AppNavigation restore gate never fires
      // mid-session; LoginScreen enables/disables on `isLoading || isBusy`.
      val isBusy: Boolean = false,
  ```

Edit 2 — `resetPassword`.

- ANCHOR (unique): `_authState.update { it.copy(isLoading = true, error = null, notice = null) }`
- Before: as above. After: `_authState.update { it.copy(isBusy = true, error = null, notice = null) }`
- In the same function replace the two `it.copy(isLoading = false, notice = NOTICE_RESET_SENT)`
  and `it.copy(isLoading = false, error = e.message)` occurrences with
  `it.copy(isBusy = false, ...)` (same other fields).

Edit 3 — `handle`.

- ANCHOR (unique):
  `_authState.update { it.copy(isLoading = true, error = null, notice = null, accountDeleted = false) }`
- After: `_authState.update { it.copy(isBusy = true, error = null, notice = null, accountDeleted = false) }`
- In `handle`'s `onSuccess` block replace `isLoading = false,` with `isBusy = false,`
  (leave `user = user,` and the rest). In `onFailure` replace
  `it.copy(isLoading = false, error = e.message)` with
  `it.copy(isBusy = false, error = e.message)`.

Edit 4 — `updateUserProfile`.

- ANCHOR (unique): `_authState.update { it.copy(isLoading = true, error = null) }`
  (inside `updateUserProfile`; Edit 2 changed the resetPassword one already, so this is
  unique).
- After: `_authState.update { it.copy(isBusy = true, error = null) }`
- In the same function replace `it.copy(isLoading = false, user = profile)` with
  `it.copy(isBusy = false, user = profile)` and `it.copy(isLoading = false, error = e.message)`
  with `it.copy(isBusy = false, error = e.message)`.

**Do NOT** change `init` (it must keep `isLoading = false`), `signOut`
(`AuthState(isLoading = false)` stays), `deleteAccount` (`isDeleting` stays),
or the `companion object`.

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/LoginScreen.kt`**

- ANCHOR (unique): `val isLoading = authState.isLoading`
- After: `val isLoading = authState.isLoading || authState.isBusy`

(All `enabled = !isLoading` usages in the file keep working unchanged.)

**Do NOT** edit `AppNavigation.kt` — its `if (authState.isLoading)` gate must stay as is.
**Do NOT** edit `ProfileScreen.kt` — account deletion already uses `isDeleting`.

**Verify:** `./gradlew :app:compileDebugKotlin` passes;
`grep -n "isBusy" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AuthViewModel.kt`
shows 6 occurrences; `grep -c "isLoading" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AuthViewModel.kt`
still shows the init/signOut occurrences.

Commit: `fix(T1.3): split AuthState.isBusy from isLoading so the restore gate stops firing mid-session`.

### T1.4 — Offline `sync()` must preserve the cached profile instead of overwriting it

**Bug:** `AuthRepository.sync()` (private, called on every sign-in and restore) rebuilds
the `User` from the remote snapshot. Offline, `network.remoteIfOnline` yields `null`, so
`stored` is an empty map and the rebuilt profile gets a fresh default alias
(`Prayas-<uid6>`), losing the user's chosen alias/username/display name — and then
`insertUser(profile)` **replaces** the cached row with that degraded copy.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AuthRepository.kt`**

- ANCHOR (unique, inside `sync`):
  ```kotlin
            val uid = firebaseUser.uid
            val snapshot = network.remoteIfOnline { users.document(uid).get().await() }
            val admin = isAdmin(uid)
            val now = System.currentTimeMillis()

            val stored = if (snapshot?.exists() == true) snapshot.data.orEmpty() else emptyMap()
  ```
- After:
  ```kotlin
            val uid = firebaseUser.uid
            val snapshot = network.remoteIfOnline { users.document(uid).get().await() }
            val admin = isAdmin(uid)
            val now = System.currentTimeMillis()

            // When the profile document could not be read (offline), seed the field map
            // from the cached row instead of empty: the rebuilt profile below would
            // otherwise overwrite the user's alias, username, display name and photo
            // with defaults, and insertUser would replace the good cached row.
            val cachedUser = database.userDao().getUserById(uid)
            val stored = when {
                snapshot?.exists() == true -> snapshot.data.orEmpty()
                cachedUser != null -> buildMap<String, Any?> {
                    cachedUser.username.takeIf { it.isNotEmpty() }?.let { put("username", it) }
                    cachedUser.displayName?.let { put("displayName", it) }
                    cachedUser.photoUrl?.let { put("photoUrl", it) }
                    cachedUser.alias.takeIf { it.isNotEmpty() }?.let { put("alias", it) }
                }
                else -> emptyMap()
            }
  ```

**Do NOT** touch the remote-write block further down in `sync()` (the
`network.remoteIfOnline { ... users.document(uid).set(patch, ...) }` part), the
`profile = User(...)` construction, or `buildOfflineProfile`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "cachedUser" app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AuthRepository.kt`
shows the new block. Commit: `fix(T1.4): keep the cached profile fields when sync runs offline`.

### T1.5 — Offline `isAdmin` must fall back to the cached row

**Bug:** `isAdmin(uid)` returns `false` whenever the `admins/{uid}` read cannot be made
(offline). Because `sync()` builds the profile with `isAdmin = admin` and replaces the
cached row, an offline sign-in **demotes an admin** until the next online sync (and the
admin panel disappears).

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AuthRepository.kt`**

- ANCHOR (unique):
  ```kotlin
    suspend fun isAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        network.remoteIfOnline { admins.document(uid).get().await() }?.exists() == true
    }
  ```
- After:
  ```kotlin
    suspend fun isAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        val remote = network.remoteIfOnline { admins.document(uid).get().await() }
        // Offline: fall back to the cached profile's admin flag instead of demoting the
        // user for the duration of the outage. sync() rebuilds the profile with whatever
        // this returns and would otherwise insert isAdmin = false over a real admin.
        remote?.exists() ?: (database.userDao().getUserById(uid)?.isAdmin == true)
    }
  ```

**Do NOT** change the doc comment above `isAdmin`, or any other use of `remoteIfOnline`.

**Verify:** `./gradlew :app:compileDebugKotlin`; re-read the function to confirm the
fallback compiles (the `?:` branch is a `Boolean`). Commit:
`fix(T1.5): fall back to the cached admin flag when the admins doc cannot be read`.

### T1.6 — Stop `refresh()` from resurrecting submitted/reset sessions

**Bug:** In `AttemptRepository.refresh()` the remote-sessions loop unconditionally
merges any remote `IN_PROGRESS` session into the mirror. If this device submitted the
run while offline (local session deleted, `ATTEMPT` + `SESSION_RESET` queued) and the
remote snapshot still shows the old `IN_PROGRESS` session, refresh **recreates** a live
session for a finished test ("resume" is offered again). Related: after an offline
submit, earlier queued `SESSION` autosave entries drain after the `SESSION_RESET` and
momentarily re-create the finished document remotely.

Three coordinated edits (one commit):

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`**
(new DAO query at the end of `OutboxDao`)

- ANCHOR (unique — the last two members of `OutboxDao`):
  ```kotlin
    @Query("DELETE FROM outbox WHERE uid = :uid")
    suspend fun clear(uid: String)
}
  ```
- After:
  ```kotlin
    @Query("DELETE FROM outbox WHERE uid = :uid")
    suspend fun clear(uid: String)

    /** Deletes queued session writes for one test; used when a run is finished locally. */
    @Query("DELETE FROM outbox WHERE uid = :uid AND kind = :kind AND docId = :testId")
    suspend fun deleteSessionWrites(uid: String, kind: String, testId: String)
}
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AttemptRepository.kt`**

Edit 1 — `submit()` purges superseded autosaves.

- ANCHOR (unique — the whole transaction block inside `submit`):
  ```kotlin
                    database.withTransaction {
                        userData.upsertAttempt(attempt.toCacheRow(uid))
                        userData.deleteSession(uid, attempt.testId)
                        outbox.enqueueAttempt(uid, attempt)
                        outbox.enqueueSessionReset(uid, attempt.testId)
                    }
  ```
- After:
  ```kotlin
                    database.withTransaction {
                        userData.upsertAttempt(attempt.toCacheRow(uid))
                        userData.deleteSession(uid, attempt.testId)
                        // Autosaves queued before the submit are superseded: the session
                        // is over, and draining them after the reset would re-create a
                        // finished run's document on the server.
                        database.outboxDao().deleteSessionWrites(
                            uid, OutboxKind.SESSION.name, attempt.testId
                        )
                        outbox.enqueueAttempt(uid, attempt)
                        outbox.enqueueSessionReset(uid, attempt.testId)
                    }
  ```

Edit 2 — `refresh()` IN_PROGRESS branch: two guards before the merge.

- ANCHOR (unique):
  ```kotlin
                if (remote.state == SessionState.IN_PROGRESS) {
                    // Merge per question so a newer snapshot from another device adds its
                    // answers instead of discarding the ones only this device has.
                    val merged = if (local == null) remote else mergeSessions(local, remote)
  ```
- After:
  ```kotlin
                if (remote.state == SessionState.IN_PROGRESS) {
                    // Do not resurrect a run this device already ended. A queued reset
                    // means "this run is gone". A local submission at or after the remote
                    // snapshot's last save means the remote view is stale. (A queued
                    // attempt cannot be matched by docId — ATTEMPT outbox ids use the
                    // attempt id, not the test id — so the timestamp comparison is the
                    // pending-submit test.)
                    if (database.outboxDao().pendingCount(
                            uid, OutboxKind.SESSION_RESET.name, remote.testId
                        ) > 0
                    ) {
                        return@forEach
                    }
                    val submittedAtMs =
                        userData.latestAttempt(uid, remote.testId)?.submittedAtMs ?: 0L
                    if (submittedAtMs >= remote.updatedAtMs) return@forEach
                    // Merge per question so a newer snapshot from another device adds its
                    // answers instead of discarding the ones only this device has.
                    val merged = if (local == null) remote else mergeSessions(local, remote)
  ```

Edit 3 — `refresh()` remote-finished branch: drop leftover autosaves too.

- ANCHOR (unique):
  ```kotlin
                } else {
                    // The run finished elsewhere; drop the local mirror unless a local
                    // write for it is still queued.
                    val pending = database.outboxDao().pendingCount(
                        uid, OutboxKind.SESSION.name, remote.testId
                    )
                    if (pending == 0) userData.deleteSession(uid, remote.testId)
                }
  ```
- After:
  ```kotlin
                } else {
                    // The run finished elsewhere; drop the local mirror unless a local
                    // write for it is still queued. When the local mirror also agrees
                    // the run is over, the queued write is a leftover autosave — delete
                    // it so the next drain cannot re-create a finished run's document.
                    val pending = database.outboxDao().pendingCount(
                        uid, OutboxKind.SESSION.name, remote.testId
                    )
                    when {
                        pending == 0 -> userData.deleteSession(uid, remote.testId)
                        local?.state == SessionState.SUBMITTED ->
                            database.outboxDao().deleteSessionWrites(
                                uid, OutboxKind.SESSION.name, remote.testId
                            )
                    }
                }
  ```

**Do NOT** modify `SessionMerge.kt`, `resetSession()`, `saveSession()`, `setBookmark()`,
or the trailing stale-mirror loop (`userData.sessions(uid).filter { it.testId !in remoteIds ... }`)
— it already has its own pending guard.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -rn "deleteSessionWrites" app/src/main/java` shows 1 DAO definition + 2 call sites;
`grep -n "return@forEach" app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AttemptRepository.kt`
shows exactly 2. Commit:
`fix(T1.6): guard refresh() against resurrecting submitted or reset sessions`.

### T1.7 — `syncCatalogue` must not wipe local tests when the remote list is empty

**Bug:** `ContentRepository.syncCatalogue()` returns early only when `remoteExams` is
empty. If exams exist remotely but the `tests` query yields none (fresh/partial
publish, or a rules regression), the transaction runs `dao.clearTests()` and upserts
nothing — the app loses its whole test list until content is republished.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`**

- ANCHOR (unique):
  ```kotlin
        val remoteTests = network.remoteIfOnline {
            testsCollection.get().await().documents.mapNotNull { it.toTestOrNull() }
        } ?: return@withContext false
  ```
- After (insert the guard immediately after this block):
  ```kotlin
        val remoteTests = network.remoteIfOnline {
            testsCollection.get().await().documents.mapNotNull { it.toTestOrNull() }
        } ?: return@withContext false
        // An empty test list is not a catalogue to adopt: clearing the mirror here
        // would leave the app test-less until content is republished. Bundled or
        // previously synced content stays until real tests arrive.
        if (remoteTests.isEmpty()) return@withContext false
  ```

**Do NOT** remove the existing `if (remoteTests.isNotEmpty()) dao.upsertTests(...)`
line inside the transaction (it stays as a harmless second guard). Do NOT touch
`seedIfEmpty`, `questions()`, or the admin functions.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "remoteTests.isEmpty" app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`
returns the new guard. Commit: `fix(T1.7): refuse to adopt an empty remote test catalogue`.

### T1.8 — Carry formula fields end-to-end (attempts, bookmarks, packs, seed script)

**Bug:** `latexFormula`/`formulaDisplay` exist on `Question`, `AttemptQuestion`,
`Bookmark` and `CachedQuestion`, and the player/result/bookmarks screens render them —
but they are dropped on the way out in four places, so a synced attempt or bookmark
loses its formula, and hand-written content packs / the seed script cannot carry one:

1. `AttemptQuestion.toWire()` — writes reference + imageUrl, not the formulas.
2. `Bookmark.toWire()` and `toBookmarkOrNull()` — same on both sides.
3. `ContentPack.kt` — `QuestionDto` has no `latexFormula`/`formulaDisplay` and the
   parser never maps them into `Question`.
4. `scripts/seed_content.js` — question documents omit `reference`, `imageUrl`,
   `latexFormula`, `formulaDisplay`, and the default pack list omits the bundled
   `current_affairs_2026.json`.

(`ContentMapping.kt` already maps all three fields for the question cache both ways —
do not touch it.)

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/UserDataMapping.kt`**

Edit 1 — `AttemptQuestion.toWire()`.

- ANCHOR (unique):
  ```kotlin
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl
)

internal fun SectionResult.toWire(): Map<String, Any> = mapOf(
  ```
- After:
  ```kotlin
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "latexFormula" to latexFormula,
    "formulaDisplay" to formulaDisplay
)

internal fun SectionResult.toWire(): Map<String, Any> = mapOf(
  ```

Edit 2 — `Bookmark.toWire()`.

- ANCHOR (unique):
  ```kotlin
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "createdAtMs" to createdAtMs
)
  ```
- After:
  ```kotlin
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "latexFormula" to latexFormula,
    "formulaDisplay" to formulaDisplay,
    "createdAtMs" to createdAtMs
)
  ```

Edit 3 — `toBookmarkOrNull()` decode side.

- ANCHOR (unique):
  ```kotlin
        imageUrl = getString("imageUrl").orEmpty(),
        createdAtMs = (get("createdAtMs") as? Number)?.toLong() ?: System.currentTimeMillis()
  ```
- After:
  ```kotlin
        imageUrl = getString("imageUrl").orEmpty(),
        latexFormula = getString("latexFormula").orEmpty(),
        formulaDisplay = getString("formulaDisplay").orEmpty(),
        createdAtMs = (get("createdAtMs") as? Number)?.toLong() ?: System.currentTimeMillis()
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/ContentPack.kt`**

Edit 4 — `QuestionDto` fields.

- ANCHOR (unique — the tail of the `QuestionDto` data class):
  ```kotlin
    val explanationHi: String? = null,
    val reference: ReferenceDto? = null,
    val imageUrl: String? = null
)
  ```
- After:
  ```kotlin
    val explanationHi: String? = null,
    val reference: ReferenceDto? = null,
    val imageUrl: String? = null,
    val latexFormula: String? = null,
    val formulaDisplay: String? = null
)
  ```

Edit 5 — parser maps them into `Question`.

- ANCHOR (unique — the tail of the `Question(...)` construction inside
  `parseContentPack`):
  ```kotlin
                    reference = reference,
                    imageUrl = imageUrl
                )
  ```
- After:
  ```kotlin
                    reference = reference,
                    imageUrl = imageUrl,
                    latexFormula = questionDto.latexFormula?.trim().orEmpty(),
                    formulaDisplay = questionDto.formulaDisplay?.trim().orEmpty()
                )
  ```

**File 3: `scripts/seed_content.js`**

Edit 6 — question documents carry the four fields.

- ANCHOR (unique):
  ```js
          explanationHi: question.explanationHi || '',
          updatedAtMs: Date.now(),
        };
  ```
- After:
  ```js
          explanationHi: question.explanationHi || '',
          reference: question.reference || {},
          imageUrl: question.imageUrl || '',
          latexFormula: question.latexFormula || '',
          formulaDisplay: question.formulaDisplay || '',
          updatedAtMs: Date.now(),
        };
  ```

Edit 7 — include the bundled current-affairs pack.

- ANCHOR (unique):
  ```js
  const defaultPacks = [
    '../app/src/main/assets/sample_content_school.json',
    '../app/src/main/assets/sample_content_competitive.json',
  ].map((relative) => path.join(__dirname, relative));
  ```
- After:
  ```js
  const defaultPacks = [
    '../app/src/main/assets/sample_content_school.json',
    '../app/src/main/assets/sample_content_competitive.json',
    '../app/src/main/assets/current_affairs_2026.json',
  ].map((relative) => path.join(__dirname, relative));
  ```

**Do NOT** edit `ContentMapping.kt`, `Attempt.kt` data classes, `OfflineCache.kt`
entity columns, or the JSON assets. Do NOT add validation for formula length — the
parser's job here is only to carry the fields.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`node --check scripts/seed_content.js` passes;
`grep -c "latexFormula" app/src/main/java/me/shutterspeedlabs/prayasnow/data/UserDataMapping.kt`
returns 4 (2 wire writes + bookmark decode + attempt decode already present).
Commit: `fix(T1.8): carry latex formula and reference fields through attempts, bookmarks, packs and the seed script`.

### T1.9 — Admin question form: let the admin pick the section

**Bug:** `QuestionFormDialog` hardcodes
`val section = test.sections.firstOrNull() ?: TestSection("${test.id}-s1", "General")`,
so every question saved from the form lands in the FIRST section of a multi-section
test; the section written at save (`sectionId = section.id`) is never chosen.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/AdminScreen.kt`**

Edit 1 — replace the hardcoded section with a selected one.

- ANCHOR (unique):
  ```kotlin
    val section = test.sections.firstOrNull() ?: TestSection("${test.id}-s1", "General")
  ```
- After:
  ```kotlin
    val sections = test.sections.ifEmpty {
        listOf(TestSection("${test.id}-s1", "General"))
    }
    var sectionIndex by remember {
        mutableIntStateOf(
            existing?.sectionId
                ?.let { id -> sections.indexOfFirst { it.id == id } }
                ?.takeIf { it >= 0 }
                ?: 0
        )
    }
    val section = sections[sectionIndex.coerceIn(sections.indices)]
  ```

Edit 2 — render a chip selector above the options list (same pattern as the
reference-source chips further down; `FilterChip`, `horizontalScroll` and
`rememberScrollState` are already imported in this file).

- ANCHOR (unique):
  ```kotlin
                Text(
                    text = stringResource(R.string.admin_options_hint),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 10.dp)
                )
  ```
- After (chips inserted before the hint):
  ```kotlin
                if (sections.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sections.forEachIndexed { chipIndex, sectionItem ->
                            FilterChip(
                                selected = sectionIndex == chipIndex,
                                onClick = { sectionIndex = chipIndex },
                                label = { Text(sectionItem.name) }
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.admin_options_hint),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 10.dp)
                )
  ```

**Do NOT** change the save site (`sectionId = section.id, sectionName = section.name`
keeps compiling because `section` is still defined), `canSave`, or
`buildReference()`. Do NOT add new string resources — chip labels are section names.

**Verify:** `./gradlew :app:compileDebugKotlin`; re-read lines 1095–1135 to confirm the
selector state and the chip row. Commit:
`fix(T1.9): choose a question's section in the admin question form`.

### T1.10 — Removing an option must not silently re-mark the correct answer

**Bug:** In `QuestionFormDialog` the option-delete button only fixes an out-of-range
`correctIndex`. Removing the option that IS the correct answer leaves `correctIndex`
pointing at the option that slid into that slot — the saved question marks a different
answer correct. Removing a lower option shifts a higher correct answer down by one and
the code misses that too.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/AdminScreen.kt`**

- ANCHOR (unique):
  ```kotlin
                            IconButton(onClick = {
                                options.removeAt(index)
                                if (correctIndex >= options.size) correctIndex = options.lastIndex
                            }) {
  ```
- After:
  ```kotlin
                            IconButton(onClick = {
                                options.removeAt(index)
                                // Indexes above the removed option shift down; the
                                // removed one leaves no correct answer at all (canSave
                                // then forces the admin to re-pick one) instead of
                                // silently marking a different option correct.
                                correctIndex = when {
                                    correctIndex > index -> correctIndex - 1
                                    correctIndex == index -> -1
                                    else -> correctIndex
                                }
                            }) {
  ```

**Do NOT** touch `canSave` (it already requires `correctIndex in options.indices`, so
`-1` blocks saving until a new correct option is selected). Do NOT change the
add-option button or the RadioButton rows.

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T1.10): re-map or clear correctIndex when an admin removes an option`.

### T1.11 — OfflineJson decoders must fail soft, and the outbox drain must survive a bad payload

**Bug:** `OfflineJson.decodeSession` throws on corrupt JSON and returns a
non-nullable `TestSession` on `""`/`"null"` input. The outbox drain (`OutboxSync.apply`,
SESSION branch) calls it unwrapped, so one corrupt row poisons every later sync with a
crash loop. `decodeSections`/`decodeStrings` throw on malformed JSON instead of
returning empty lists.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`**
(all three edits are inside the `internal object OfflineJson` block)

Edit 1 — `decodeSession` becomes nullable and never throws.

- ANCHOR (unique):
  ```kotlin
    fun decodeSession(json: String): TestSession = gson.fromJson(json, TestSession::class.java)
  ```
- After:
  ```kotlin
    /** A payload that will not decode is a dropped row, not a crashed drain loop. */
    fun decodeSession(json: String): TestSession? = when {
        json.isBlank() -> null
        else -> runCatching { gson.fromJson(json, TestSession::class.java) }.getOrNull()
    }
  ```

Edit 2 — `decodeSections`.

- ANCHOR (unique):
  ```kotlin
    fun decodeSections(json: String): List<TestSection> =
        gson.fromJson(json, sectionListType) ?: emptyList()
  ```
- After:
  ```kotlin
    fun decodeSections(json: String): List<TestSection> =
        runCatching { gson.fromJson(json, sectionListType) }.getOrNull().orEmpty()
  ```

Edit 3 — `decodeStrings`.

- ANCHOR (unique):
  ```kotlin
    fun decodeStrings(json: String): List<String> =
        gson.fromJson(json, stringListType) ?: emptyList()
  ```
- After:
  ```kotlin
    fun decodeStrings(json: String): List<String> =
        runCatching { gson.fromJson(json, stringListType) }.getOrNull().orEmpty()
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/sync/OutboxSync.kt`**
(the only unwrapped `decodeSession` caller — verified by grep; AttemptRepository's
call sites already handle nullability)

- ANCHOR (unique — the SESSION branch of `apply`):
  ```kotlin
            OutboxKind.SESSION -> {
                val session = OfflineJson.decodeSession(entry.payloadJson)
                remoteCall {
  ```
- After:
  ```kotlin
            OutboxKind.SESSION -> {
                // A payload that will not decode can never be delivered; drop the entry
                // instead of crashing the drain loop (and every later sync with it).
                val session = OfflineJson.decodeSession(entry.payloadJson)
                if (session == null) {
                    database.outboxDao().delete(entry.id)
                    return
                }
                remoteCall {
  ```

**Do NOT** change `decodeAttempt`/`decodeBookmark` signatures, `encodeX` functions, or
`decodeReference`. Do NOT wrap AttemptRepository call sites in extra try/catch — they
already compile unchanged with a nullable return.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "fun decodeSession" app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`
shows `TestSession?`. Commit:
`fix(T1.11): make offline JSON decoding fail soft and drop undecodable outbox entries`.

### T1.12 — Question reports: no double-sends, and the report must name what the reporter saw

**Bugs:**
1. `PlayerViewModel.reportQuestion` has no in-flight guard — double-tapping **Send**
   files two identical reports (Firestore has no uniqueness rule to stop it).
2. The report copies `question.options[question.correctIndex]` as `markedAnswer`, but
   its own doc comment promises "what the reporter saw": it must copy the reporter's
   SELECTED option, so an admin triaging a wrong-answer complaint sees the answer being
   complained about, not the key.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/PlayerViewModel.kt`**

Edit 1 — add the state field.

- ANCHOR (unique):
  ```kotlin
    val reportSent: Boolean = false,
    val reportFailed: Boolean = false,
  ```
- After:
  ```kotlin
    val reportSent: Boolean = false,
    val reportFailed: Boolean = false,
    val reportSending: Boolean = false,
  ```

Edit 2 — replace the whole `reportQuestion` function.

- ANCHOR (unique — the entire function):
  ```kotlin
    fun reportQuestion(reason: ReportReason, comment: String) {
        val question = _uiState.value.currentQuestion ?: return
        val user = uid ?: return
        _uiState.update { it.copy(reportSent = false, reportFailed = false) }
        viewModelScope.launch {
            val outcome = reportRepository.submit(
                QuestionReport(
                    questionId = question.id,
                    testId = testId,
                    examId = question.examId,
                    uid = user,
                    reason = reason,
                    comment = comment.trim(),
                    questionText = question.text,
                    markedAnswer = question.options.getOrElse(question.correctIndex) { "" }
                )
            )
            _uiState.update {
                it.copy(reportSent = outcome.isSuccess, reportFailed = outcome.isFailure)
            }
        }
    }
  ```
- After:
  ```kotlin
    fun reportQuestion(reason: ReportReason, comment: String) {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        val user = uid ?: return
        // One report per question view: an in-flight send cannot be double-fired.
        if (state.reportSending) return
        val selectedIndex = state.responses[question.id]?.selectedIndex ?: -1
        _uiState.update {
            it.copy(reportSending = true, reportSent = false, reportFailed = false)
        }
        viewModelScope.launch {
            val outcome = reportRepository.submit(
                QuestionReport(
                    questionId = question.id,
                    testId = testId,
                    examId = question.examId,
                    uid = user,
                    reason = reason,
                    comment = comment.trim(),
                    questionText = question.text,
                    // What the reporter picked, not the answer key: the admin triaging a
                    // wrong-answer flag needs to see the answer being complained about.
                    markedAnswer = question.options.getOrElse(selectedIndex) { "" }
                )
            )
            _uiState.update {
                it.copy(
                    reportSending = false,
                    reportSent = outcome.isSuccess,
                    reportFailed = outcome.isFailure
                )
            }
        }
    }
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/components/AppComponents.kt`**

Edit 3 — `ReportQuestionDialog` accepts `sending` and disables the button.

- ANCHOR (unique — the parameter list):
  ```kotlin
fun ReportQuestionDialog(
    sent: Boolean,
    failed: Boolean,
    onDismiss: () -> Unit,
    onSend: (ReportReason, String) -> Unit
) {
  ```
- After:
  ```kotlin
fun ReportQuestionDialog(
    sent: Boolean,
    failed: Boolean,
    sending: Boolean = false,
    onDismiss: () -> Unit,
    onSend: (ReportReason, String) -> Unit
) {
  ```

Edit 4 — confirm button.

- ANCHOR (unique):
  ```kotlin
                TextButton(
                    onClick = { reason?.let { onSend(it, comment) } },
                    enabled = reason != null
                ) {
                    Text(stringResource(R.string.report_submit))
                }
  ```
- After:
  ```kotlin
                TextButton(
                    onClick = { reason?.let { onSend(it, comment) } },
                    enabled = reason != null && !sending
                ) {
                    Text(
                        stringResource(
                            if (sending) R.string.report_sending else R.string.report_submit
                        )
                    )
                }
  ```

(`R.string.report_sending` already exists in `values/strings.xml` — it is currently
unused and task T4.2 is explicitly forbidden from removing it.)

**File 3: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`**

Edit 5 — pass the flag through.

- ANCHOR (unique):
  ```kotlin
        ReportQuestionDialog(
            sent = state.reportSent,
            failed = state.reportFailed,
  ```
- After:
  ```kotlin
        ReportQuestionDialog(
            sent = state.reportSent,
            failed = state.reportFailed,
            sending = state.reportSending,
  ```

**Do NOT** change `dismissReportStatus`, `submit()`, or `ReportRepository`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "reportSending" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/PlayerViewModel.kt`
shows 4 occurrences. Commit:
`fix(T1.12): guard against double report sends and report the marked answer, not the key`.

### T1.13 — Account-deletion residue: reports and leaderboard entries (FLAGGED — skip unless the user approves)

**Status:** SKIP by default. This task edits `firestore.rules` and `functions/index.js`,
deletes Cloud-Function-owned data, and requires a rules deploy plus a rules-test run.
Execute only if the user explicitly approves.

**Bug:** `deleteAccount()` wipes `users/{uid}/**` and the profile doc, but the user's
`questionReports/{id}` documents (top-level collection, `delete: if false` in rules)
and their `leaderboard/{examId}/entries/{uid}` / `weeklyLeaderboard/.../entries/{uid}`
documents (Cloud-Function-owned) stay behind forever — a deleted account keeps
appearing on leaderboards and keeps holding reports.

**Design:**
1. `firestore.rules` — let a reporter delete their own report:
   - ANCHOR (unique): `      allow delete: if false;` inside the
     `match /questionReports/{reportId}` block (lines ~64–81).
   - After: `      allow delete: if isSelf(resource.data.uid);`
   - Update the block's leading comment to mention retraction/account cleanup.
2. `functions/index.js` — add a Firestore trigger on profile deletion that removes the
   user's reports and leaderboard entries:
   - FIRST read the import block at the top of `functions/index.js` and mirror its
     style (the file already uses `onDocumentCreated` from `firebase-functions/v2/firestore`
     and a module-level `db`).
   - Add:
     ```js
     /**
      * The profile document is the last thing deleteAccount() removes, so its delete is
      * the "account is gone" signal. Clean up the residue the client cannot reach:
      * question reports and every leaderboard entry the onAttemptSubmitted trigger wrote.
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
     ```
   - Import `onDocumentDeleted` from `firebase-functions/v2/firestore` the same way the
     existing import is written.
   - Weekly boards (`weeklyLeaderboard/{week}/exams/{examId}/entries/{uid}`) are
     intentionally left: old weeks age out and sweeping every past week is not worth
     a collection walk. Note this in a comment.
3. `tools/rules-test/rules.test.js` — update the questionReports block:
   - ANCHOR: `await assertFails(deleteDoc(doc(admin, 'questionReports/x5')));`
   - After:
     ```js
     await assertSucceeds(deleteDoc(doc(student, 'questionReports/x5')));
     await assertFails(deleteDoc(doc(other, 'questionReports/x6')));
     ```
     where a fresh `x6` report is first created by `student` in the same test case
     (mirror how `x5` was created two lines above).
   - **Deploy the rules and run the emulator suite before committing**:
     `firebase deploy --only firestore:rules` and the project's rules-test command
     from `tools/rules-test/` (check its README/package.json — never invent a command).

**Do NOT** touch anything else in the rules file or functions file. If the emulator or
deploy step is not possible in this environment, STOP, log `STOPPED (needs deploy)`,
and leave the tree unchanged.

**Verify (when executed):** rules deploy succeeds; rules tests pass; `npx tsc --noEmit`
or `node --check functions/index.js` passes. Commit:
`fix(T1.13): clean up reports and leaderboard entries when an account is deleted`.

## P2 — Correctness

### T2.1 — Offline sign-in must show a network error, not "something went wrong"

**Bug:** `AuthRepository.toAuthFailure()` maps `FirebaseNetworkException` to a friendly
offline message, but the newer SDK also surfaces `FirebaseAuthNetworkException`, which
falls through to the generic "Something went wrong. Please try again."

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AuthRepository.kt`**

Edit 1 — import (alphabetical order).

- ANCHOR (unique): `import com.google.firebase.auth.FirebaseAuthInvalidUserException`
- After it, add: `import com.google.firebase.auth.FirebaseAuthNetworkException`

Edit 2 — the when branch.

- ANCHOR (unique):
  ```kotlin
        is FirebaseNetworkException -> AuthFailure(
            "No internet connection. Check your network and try again."
        )
  ```
- After:
  ```kotlin
        is FirebaseNetworkException -> AuthFailure(
            "No internet connection. Check your network and try again."
        )
        is FirebaseAuthNetworkException -> AuthFailure(
            "No internet connection. Check your network and try again."
        )
  ```

**STOP rule:** if `FirebaseAuthNetworkException` does not resolve with this Firebase BoM
(`./gradlew :app:compileDebugKotlin` fails on the import), STOP the task, log
`STOPPED (class not in this SDK version)`, revert both edits, and continue with T2.2.

**Do NOT** reorder the existing when branches or touch `runAuth`/`recoverCatching`.

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T2.1): map FirebaseAuthNetworkException to the offline message`.

### T2.2 — Leaderboard: failed loads must surface as errors; drop dead state

**Bugs:**
1. `LeaderboardRepository.read` uses `remote { }.orEmpty()`, so a failed load renders an
   EMPTY board — which reads like "nobody has attempted this exam". `remoteCall` throws
   and the ViewModel's `runCatching` already shows an error state.
2. `LeaderboardUiState.meAllTime`/`meWeekly`/`myEntry` have zero usages in
   `LeaderboardScreen` (grep-verified), yet every leaderboard open performs two extra
   Firestore reads (`myAllTime`, `myWeekly`) to fill them.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/LeaderboardRepository.kt`**

Edit 1 — `read` throws on failure.

- ANCHOR (unique):
  ```kotlin
    private suspend fun read(collection: CollectionReference, limit: Long) =
        withContext(Dispatchers.IO) {
            remote {
                collection
                    .orderBy("bestPercent", Query.Direction.DESCENDING)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toEntryOrNull() }
            }.orEmpty()
        }
  ```
- After:
  ```kotlin
    private suspend fun read(collection: CollectionReference, limit: Long) =
        withContext(Dispatchers.IO) {
            // remoteCall, not remote: a failed load must surface as an error state, not
            // as an empty board that reads like "nobody has attempted this exam".
            remoteCall {
                collection
                    .orderBy("bestPercent", Query.Direction.DESCENDING)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toEntryOrNull() }
            }
        }
  ```

Edit 2 — delete the two unused reads and their helper.

- ANCHOR (unique — the whole block from the doc comment through `readOne`):
  ```kotlin
    /**
     * The signed-in user's own row, which may sit outside the page the board returns. The
     * rank shown for it is the position within that page or, below it, "not in the top N"
     * rather than a number nobody counted.
     */
    suspend fun myAllTime(examId: String, uid: String): LeaderboardEntry? =
        readOne(allTime(examId).document(uid))

    suspend fun myWeekly(weekKey: String, examId: String, uid: String): LeaderboardEntry? =
        readOne(weekly(weekKey, examId).document(uid))

    private suspend fun read(collection: CollectionReference, limit: Long) =
  ```
  (This anchor includes the line that opens `read`; the replacement keeps that line.)
- After:
  ```kotlin
    private suspend fun read(collection: CollectionReference, limit: Long) =
  ```

Edit 3 — delete `readOne` (now unused).

- ANCHOR (unique):
  ```kotlin
    private suspend fun readOne(document: com.google.firebase.firestore.DocumentReference) =
        withContext(Dispatchers.IO) {
            remote { document.get().await() }?.toEntryOrNull()
        }

  ```
- After: (delete — empty)

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/LeaderboardViewModel.kt`**

Edit 4 — drop the dead fields.

- ANCHOR (unique):
  ```kotlin
    val allTime: List<LeaderboardEntry> = emptyList(),
    val weekly: List<LeaderboardEntry> = emptyList(),
    val meAllTime: LeaderboardEntry? = null,
    val meWeekly: LeaderboardEntry? = null,
    val error: String? = null
) {
    val entries: List<LeaderboardEntry> get() = if (showWeekly) weekly else allTime
    val myEntry: LeaderboardEntry? get() = if (showWeekly) meWeekly else meAllTime
}
  ```
- After:
  ```kotlin
    val allTime: List<LeaderboardEntry> = emptyList(),
    val weekly: List<LeaderboardEntry> = emptyList(),
    val error: String? = null
) {
    val entries: List<LeaderboardEntry> get() = if (showWeekly) weekly else allTime
}
  ```

Edit 5 — stop fetching the user's own rows.

- ANCHOR (unique):
  ```kotlin
            val boards = runCatching {
                Triple(
                    leaderboardRepository.allTimeBoard(examId),
                    leaderboardRepository.weeklyBoard(weekKey, examId),
                    uid?.let {
                        Pair(
                            leaderboardRepository.myAllTime(examId, it),
                            leaderboardRepository.myWeekly(weekKey, examId, it)
                        )
                    }
                )
            }
            boards.onSuccess { (allTime, weeklyRows, mine) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        examName = exam?.name.orEmpty(),
                        myUid = uid,
                        weekKey = weekKey,
                        allTime = allTime,
                        weekly = weeklyRows,
                        meAllTime = mine?.first,
                        meWeekly = mine?.second
                    )
                }
            }.onFailure {
  ```
- After:
  ```kotlin
            val boards = runCatching {
                Pair(
                    leaderboardRepository.allTimeBoard(examId),
                    leaderboardRepository.weeklyBoard(weekKey, examId)
                )
            }
            boards.onSuccess { (allTime, weeklyRows) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        examName = exam?.name.orEmpty(),
                        myUid = uid,
                        weekKey = weekKey,
                        allTime = allTime,
                        weekly = weeklyRows
                    )
                }
            }.onFailure {
  ```

**Do NOT** edit `LeaderboardScreen.kt` (it never read those fields) or the
`LeaderboardEntry` mapping at the bottom of the repository file.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "myAllTime\|meAllTime\|myEntry" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/LeaderboardViewModel.kt app/src/main/java/me/shutterspeedlabs/prayasnow/repository/LeaderboardRepository.kt`
returns nothing. Commit:
`fix(T2.2): surface leaderboard load failures and drop the unused my-row reads`.

### T2.3 — Admin deactivation must use set+merge, not update

**Bug:** `deleteExam` batches `update(..., "isActive", false)` and `deleteTest`/
`deleteQuestion` call `.update("isActive", false)`. Firestore `update` FAILS on a
document that does not exist remotely — so deactivating locally-seeded content that was
never published fails, and in `deleteExam` one missing test document aborts the whole
batch, leaving the exam half-deactivated.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`**

Edit 1 — import.

- ANCHOR (unique): `import com.google.firebase.firestore.FirebaseFirestore`
- After it, add: `import com.google.firebase.firestore.SetOptions`

Edit 2 — `deleteExam`.

- ANCHOR (unique):
  ```kotlin
            val batch = firestore.batch()
            batch.update(examsCollection.document(examId), "isActive", false)
            val tests = dao.testsForExamOnce(examId)
            tests.forEach { batch.update(testsCollection.document(it.id), "isActive", false) }
  ```
- After:
  ```kotlin
            val batch = firestore.batch()
            // set+merge, not update: a document that exists in the mirror but not
            // remotely (seeded locally, never published) must deactivate locally instead
            // of failing the whole batch on a missing document.
            batch.set(
                examsCollection.document(examId),
                mapOf("isActive" to false),
                SetOptions.merge()
            )
            val tests = dao.testsForExamOnce(examId)
            tests.forEach {
                batch.set(
                    testsCollection.document(it.id),
                    mapOf("isActive" to false),
                    SetOptions.merge()
                )
            }
  ```

Edit 3 — `deleteTest`.

- ANCHOR (unique): `remoteCall { testsCollection.document(testId).update("isActive", false).await() }`
- After:
  ```kotlin
            remoteCall {
                testsCollection.document(testId)
                    .set(mapOf("isActive" to false), SetOptions.merge())
                    .await()
            }
  ```

Edit 4 — `deleteQuestion`.

- ANCHOR (unique):
  `remoteCall { questionsCollection.document(question.id).update("isActive", false).await() }`
- After:
  ```kotlin
            remoteCall {
                questionsCollection.document(question.id)
                    .set(mapOf("isActive" to false), SetOptions.merge())
                    .await()
            }
  ```

**Do NOT** touch `refreshTestAggregates` (its update is already runCatching-wrapped and
targets a document that exists), `publishPack`, or `saveExam`/`saveTest`/`saveQuestion`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n '"isActive", false' app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`
returns nothing. Commit:
`fix(T2.3): deactivate admin content with set+merge so missing documents cannot abort it`.

### T2.4 — Cross-device attempt and bookmark deletions must reach the mirror

**Bug:** `AttemptRepository.refresh()` only UPSERTS remote attempts and bookmarks. A
submission or bookmark deleted remotely (cleanup on another device) stays in the local
mirror forever, so history and bookmarks show entries that no longer exist.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`**

Edit 1 — `UserDataDao`: single-attempt delete.

- ANCHOR (unique):
  ```kotlin
    @Query("DELETE FROM attempts WHERE uid = :uid")
    suspend fun clearAttempts(uid: String)
  ```
- After:
  ```kotlin
    @Query("DELETE FROM attempts WHERE uid = :uid")
    suspend fun clearAttempts(uid: String)

    @Query("DELETE FROM attempts WHERE uid = :uid AND attemptId = :attemptId")
    suspend fun deleteAttempt(uid: String, attemptId: String)
  ```

Edit 2 — `UserDataDao`: full bookmark list read for the sweep.

- ANCHOR (unique — the last member of `UserDataDao`):
  ```kotlin
    @Query("DELETE FROM bookmarks WHERE uid = :uid")
    suspend fun clearBookmarks(uid: String)
}
  ```
- After:
  ```kotlin
    @Query("DELETE FROM bookmarks WHERE uid = :uid")
    suspend fun clearBookmarks(uid: String)

    @Query("SELECT * FROM bookmarks WHERE uid = :uid ORDER BY createdAtMs DESC")
    suspend fun bookmarks(uid: String): List<CachedBookmark>
}
  ```

Edit 3 — `OutboxDao`: kind-agnostic pending check.

- ANCHOR (unique — must be applied AFTER T1.6 added `deleteSessionWrites`; if that
  query is missing, STOP and do T1.6 first):
  ```kotlin
    /** Deletes queued session writes for one test; used when a run is finished locally. */
    @Query("DELETE FROM outbox WHERE uid = :uid AND kind = :kind AND docId = :testId")
    suspend fun deleteSessionWrites(uid: String, kind: String, testId: String)
}
  ```
- After:
  ```kotlin
    /** Deletes queued session writes for one test; used when a run is finished locally. */
    @Query("DELETE FROM outbox WHERE uid = :uid AND kind = :kind AND docId = :testId")
    suspend fun deleteSessionWrites(uid: String, kind: String, testId: String)

    /** Any queued write for a document, restricted to the given kinds. */
    @Query("SELECT COUNT(*) FROM outbox WHERE uid = :uid AND docId = :docId AND kind IN (:kinds)")
    suspend fun pendingCountForDoc(uid: String, docId: String, kinds: List<String>): Int
}
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AttemptRepository.kt`**

Edit 4 — attempts sweep.

- ANCHOR (unique):
  ```kotlin
        network.remoteIfOnline {
            attemptsCollection(uid).orderBy("submittedAtMs", Query.Direction.DESCENDING).get().await()
                .documents
                .mapNotNull { it.toAttemptOrNull() }
                .takeIf { it.isNotEmpty() }
                ?.let { rows -> userData.upsertAttempts(rows.map { it.toCacheRow(uid) }) }
        }
  ```
- After:
  ```kotlin
        network.remoteIfOnline {
            val remoteAttempts = attemptsCollection(uid)
                .orderBy("submittedAtMs", Query.Direction.DESCENDING).get().await()
                .documents
                .mapNotNull { it.toAttemptOrNull() }
            if (remoteAttempts.isNotEmpty()) {
                userData.upsertAttempts(remoteAttempts.map { it.toCacheRow(uid) })
            }
            // A submission removed remotely is authoritative once this device has
            // nothing queued for it; otherwise a cross-device cleanup would never
            // reach the mirror.
            val remoteAttemptIds = remoteAttempts.map { it.attemptId }.toSet()
            userData.attempts(uid)
                .filter { it.attemptId !in remoteAttemptIds }
                .forEach { stale ->
                    val pending = database.outboxDao().pendingCount(
                        uid, OutboxKind.ATTEMPT.name, stale.attemptId
                    )
                    if (pending == 0) userData.deleteAttempt(uid, stale.attemptId)
                }
        }
  ```

Edit 5 — bookmarks sweep.

- ANCHOR (unique):
  ```kotlin
        network.remoteIfOnline {
            bookmarksCollection(uid).get().await().documents.mapNotNull { it.toBookmarkOrNull() }
                .takeIf { it.isNotEmpty() }
                ?.let { rows -> userData.upsertBookmarks(rows.map { it.toCacheRow(uid) }) }
        }
        Unit
  ```
- After:
  ```kotlin
        network.remoteIfOnline {
            val remoteBookmarks = bookmarksCollection(uid).get().await().documents
                .mapNotNull { it.toBookmarkOrNull() }
            if (remoteBookmarks.isNotEmpty()) {
                userData.upsertBookmarks(remoteBookmarks.map { it.toCacheRow(uid) })
            }
            // Same rule as attempts: a bookmark deleted on another device is
            // authoritative once no add/remove for it is queued here.
            val remoteBookmarkIds = remoteBookmarks.map { it.questionId }.toSet()
            userData.bookmarks(uid)
                .filter { it.questionId !in remoteBookmarkIds }
                .forEach { stale ->
                    val pending = database.outboxDao().pendingCountForDoc(
                        uid,
                        stale.questionId,
                        listOf(OutboxKind.BOOKMARK_ADD.name, OutboxKind.BOOKMARK_REMOVE.name)
                    )
                    if (pending == 0) userData.deleteBookmark(uid, stale.questionId)
                }
        }
        Unit
  ```

**Do NOT** touch the session blocks (T1.6 owns them), `setBookmark`, or
`clearLocalUserData`. The sweep runs only inside `remoteIfOnline` — offline, nothing
is deleted.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "deleteAttempt\|pendingCountForDoc\|suspend fun bookmarks(" app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`
shows all three additions. Commit:
`fix(T2.4): apply remote attempt and bookmark deletions to the offline mirror`.

### T2.5 — The "Continue" card must not offer a test that no longer exists

**Bug:** `HomeViewModel` builds `ContinueTest` from the active session even when the
test itself is gone from the catalogue (deactivated/deleted) — the card shows an empty
title, total 0, and resuming navigates to a dead screen.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/HomeViewModel.kt`**

- ANCHOR (unique):
  ```kotlin
            val continueTest = session?.let { active ->
                val test = tests.firstOrNull { it.id == active.testId }
                ContinueTest(
                    testId = active.testId,
                    testTitle = test?.title.orEmpty(),
                    mode = active.mode,
                    answered = active.answeredCount,
                    total = test?.questionCount ?: 0
                )
            }
  ```
- After:
  ```kotlin
            val continueTest = session?.let { active ->
                // A session whose test has been deactivated or deleted must not produce
                // a "continue" card for a test that cannot be opened.
                val test = tests.firstOrNull { it.id == active.testId } ?: return@let null
                ContinueTest(
                    testId = active.testId,
                    testTitle = test.title,
                    mode = active.mode,
                    answered = active.answeredCount,
                    total = test.questionCount
                )
            }
  ```

**Do NOT** change the `daily`/`recommended` logic or the `combine` argument list.

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T2.5): hide the continue card when the session's test is gone`.

### T2.6 — Stale responses must not leak into a restarted player

**Bug:** `PlayerViewModel.load()` copies ALL stored responses into the new session. If
questions were deactivated/removed since the run started, the player, the palette
counts and the grade carry "ghost" answers for questions no longer on the paper.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/PlayerViewModel.kt`**

- ANCHOR (unique):
  ```kotlin
            val resumed = base.copy(
                testId = testId,
                examId = loadedTest.examId,
                mode = mode,
                currentIndex = index,
                remainingSeconds = remaining,
                updatedAtMs = now,
                responses = base.responses
            )
  ```
- After:
  ```kotlin
            // Responses for questions that are no longer active (removed or deactivated
            // since the run started) must not leak into the player: the palette counts
            // and the grading would count ghosts.
            val allowedIds = questions.map { it.id }.toSet()
            val resumed = base.copy(
                testId = testId,
                examId = loadedTest.examId,
                mode = mode,
                currentIndex = index,
                remainingSeconds = remaining,
                updatedAtMs = now,
                responses = base.responses.filterKeys { it in allowedIds }
            )
  ```

**Do NOT** change the `base`/`stored`/`index` logic above it, or `submit()`.

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T2.6): drop responses for questions that are no longer active`.

### T2.7 — Test detail's last-attempt card must update live

**Bug:** `TestDetailViewModel.load()` reads `latestAttempt` once. Finish the test,
come back to the detail screen from the backstack, and the "last attempt" card shows
the OLD score. The session below it was already made live for the same reason (its
comment says so); the attempt card needs the same treatment. This is the intended use
of the `attemptsForTest` flow — it is NOT dead code and must not be removed by T4.1.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/TestDetailViewModel.kt`**

- ANCHOR (unique):
  ```kotlin
            if (uid != null) {
                // The mode buttons refuse a fresh start while a session is open, so that
  ```
- After:
  ```kotlin
            if (uid != null) {
                // The last-attempt card must follow new submissions live: reading it once
                // went stale when the user returned to this screen after finishing the
                // test again.
                viewModelScope.launch {
                    attemptRepository.attemptsForTest(uid, testId).collect { rows ->
                        _uiState.update { it.copy(lastAttempt = rows.firstOrNull()) }
                    }
                }
                // The mode buttons refuse a fresh start while a session is open, so that
  ```

**Do NOT** remove the one-shot `latestAttempt` read (it pulls a first remote attempt
into the mirror on a fresh install), the session collector below, or the
`TestDetailUiState` shape.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "attemptsForTest" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/TestDetailViewModel.kt`
returns the new collector. Commit:
`fix(T2.7): keep the test detail's last-attempt card in sync with new submissions`.

### T2.8 — Admin writes must fail fast and clearly when offline

**Bug:** Admin save/delete functions call Firestore through `remoteCall` with no
connectivity check; on a dead network each write parks for the full 10-second timeout
before failing with a generic message.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`**

Edit 1 — add the guard helper.

- ANCHOR (unique):
  ```kotlin
    private suspend fun refreshTestAggregates(testId: String) {
  ```
- Before it, insert:
  ```kotlin
    /** Admin writes must not park for ten seconds on a dead network. */
    private fun requireOnline() {
        if (!network.isOnline) {
            throw ContentException("You are offline. Reconnect to publish changes.")
        }
    }

  ```

Edit 2 — call it first inside `runCatching` in all eight admin write paths. Insert
`            requireOnline()` as the FIRST statement inside `runCatching {` directly
following each of these unique ANCHOR pairs (one edit per function; do all eight):

1. ```kotlin
    suspend fun saveExam(exam: Exam): Result<Exam> = withContext(Dispatchers.IO) {
        runCatching {
   ```
2. ```kotlin
    suspend fun saveTest(test: Test): Result<Test> = withContext(Dispatchers.IO) {
        runCatching {
   ```
3. ```kotlin
    suspend fun saveQuestion(question: Question): Result<Question> = withContext(Dispatchers.IO) {
        runCatching {
   ```
4. ```kotlin
    suspend fun deleteExam(examId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
   ```
5. ```kotlin
    suspend fun deleteTest(testId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
   ```
6. ```kotlin
    suspend fun deleteQuestion(question: Question): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
   ```
7. ```kotlin
    suspend fun importContent(json: String): Result<ContentPack> = withContext(Dispatchers.IO) {
        runCatching {
   ```
8. ```kotlin
    suspend fun publishStarterContent(): Result<ContentPack> = withContext(Dispatchers.IO) {
        runCatching {
   ```

Example result (saveExam):
```kotlin
    suspend fun saveExam(exam: Exam): Result<Exam> = withContext(Dispatchers.IO) {
        runCatching {
            requireOnline()
            require(exam.id.isNotBlank()) { "Exam id is missing." }
```

**Do NOT** touch `syncCatalogue`, `seedIfEmpty`, `questions()` or the read flows — they
already handle offline via the mirror. Do NOT remove `requireOnline()` from any
function once inserted.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -c "requireOnline()" app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`
returns 9 (1 definition body check + 8 call sites — definition line included, so the
grep count is 8 call sites + 1 in the definition = 9 total lines containing it;
if you get 8 you missed the definition, if fewer you missed a call site).
Commit: `fix(T2.8): refuse admin writes up front when the device is offline`.

### T2.9 — VERIFIED ALREADY CORRECT: importContent grouping (no change)

During planning this finding was re-verified against the code:
`ContentRepository.importContent` (mirror block) ALREADY groups per test:

```kotlin
            pack.tests.forEach { test ->
                dao.deleteQuestionsForTest(test.id)
                dao.upsertQuestions(
                    pack.questions.filter { it.testId == test.id }.map { it.toCache() }
                )
            }
```

There is nothing to fix. **Do not edit the file.** Log `SKIPPED (verified already
correct)` in the review-fix log. No commit.

### T2.10 — Home: precompute per-exam test counts; exam cards open their exam

**Bugs:**
1. `HomeScreen` recomputes `state.tests.count { it.examId == exam.id }` for every exam
   on every recomposition (O(exams × tests) inside a LazyRow item).
2. Tapping an exam card calls `onOpenExams` — it opens the exams LIST instead of that
   exam's detail screen, even though `Route.exam()` and `Route.EXAM_DETAIL` exist.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/HomeViewModel.kt`**

Edit 1 — state field.

- ANCHOR (unique):
  ```kotlin
    val stats: UserStats = UserStats(),
    val continueTest: ContinueTest? = null
)
  ```
- After:
  ```kotlin
    val stats: UserStats = UserStats(),
    val testCountByExam: Map<String, Int> = emptyMap(),
    val continueTest: ContinueTest? = null
)
  ```

Edit 2 — compute it in the combine.

- ANCHOR (unique):
  ```kotlin
                recentAttempts = attempts.take(3),
                stats = stats,
                continueTest = continueTest
  ```
- After:
  ```kotlin
                recentAttempts = attempts.take(3),
                stats = stats,
                testCountByExam = tests.groupingBy { it.examId }.eachCount(),
                continueTest = continueTest
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/HomeScreen.kt`**

Edit 3 — `HomeScreen` parameter.

- ANCHOR (unique):
  ```kotlin
fun HomeScreen(
    displayName: String?,
    onOpenProfile: () -> Unit,
    onOpenExams: () -> Unit,
  ```
- After:
  ```kotlin
fun HomeScreen(
    displayName: String?,
    onOpenProfile: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenExam: (String) -> Unit,
  ```

Edit 4 — pass it into `HomeContent`.

- ANCHOR (unique):
  ```kotlin
            HomeContent(
                state = state,
                displayName = displayName,
                padding = padding,
                onOpenExams = onOpenExams,
  ```
- After:
  ```kotlin
            HomeContent(
                state = state,
                displayName = displayName,
                padding = padding,
                onOpenExams = onOpenExams,
                onOpenExam = onOpenExam,
  ```

Edit 5 — `HomeContent` parameter.

- ANCHOR (unique):
  ```kotlin
private fun HomeContent(
    state: HomeUiState,
    displayName: String?,
    padding: PaddingValues,
    onOpenExams: () -> Unit,
  ```
- After: same with `onOpenExam: (String) -> Unit,` added after the `onOpenExams` line.

Edit 6 — the exam card.

- ANCHOR (unique):
  ```kotlin
                    items(state.exams, key = { it.id }) { exam ->
                        val count = state.tests.count { it.examId == exam.id }
                        ExamCard(
                            exam = exam,
                            testCount = count,
                            onClick = onOpenExams,
                            modifier = Modifier.width(250.dp)
                        )
                    }
  ```
- After:
  ```kotlin
                    items(state.exams, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            testCount = state.testCountByExam[exam.id] ?: 0,
                            onClick = { onOpenExam(exam.id) },
                            modifier = Modifier.width(250.dp)
                        )
                    }
  ```

**File 3: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/navigation/MainScreen.kt`**

Edit 7 — wire the route.

- ANCHOR (unique):
  ```kotlin
                    onOpenExams = { navController.navigateTab(Route.EXAMS) },
  ```
- After:
  ```kotlin
                    onOpenExams = { navController.navigateTab(Route.EXAMS) },
                    onOpenExam = { navController.navigate(Route.exam(it)) { launchSingleTop = true } },
  ```

**Do NOT** change the "See all" header action (it keeps `onOpenExams`), `Route`, or the
other HomeScreen callbacks.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "onOpenExam" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/HomeScreen.kt`
returns 5 lines (param, pass-through, HomeContent param, call site comment none —
expect exactly: HomeScreen param, HomeContent call, HomeContent param, ExamCard call).
Commit: `fix(T2.10): precompute exam test counts and open the exam from its card`.

### T2.11 — Remove the duplicate MIGRATION_7_8

**Bug:** `MIGRATION_7_8` adds the exact same columns as `MIGRATION_6_7` (both are
idempotent `addColumnIfMissing` calls on `cached_questions`), so 7→8 is a no-op
migration that only exists to bump the schema version. It is confusing dead weight.
Devices still at version 7 fall back to the destructive reset and re-pull their data
from Firestore (`.fallbackToDestructiveMigration()` stays).

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/AppDatabase.kt`**

Edit 1 — delete the migration and its doc comment.

- ANCHOR (unique):
  ```kotlin
        /** Unicode formula display text, kept beside the LaTeX source of a question. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
            }
        }

  ```
- After: (delete — empty string; keep the surrounding blank lines as they are)

Edit 2 — registration list.

- ANCHOR (unique):
  ```kotlin
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
  ```
- After:
  ```kotlin
                    // MIGRATION_7_8 was removed: it only duplicated MIGRATION_6_7's
                    // columns. Devices still at version 7 take the destructive reset and
                    // re-pull their data from Firestore.
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
  ```

**Do NOT** change `version = 8`, `exportSchema`, `MIGRATION_4_5`/`5_6`/`6_7`,
`addColumnIfMissing`, or `.fallbackToDestructiveMigration()`.

**Verify:** `./gradlew :app:assembleDebug` (kapt regenerates; schema JSON for v8 must be
unchanged — `git status` must show only `AppDatabase.kt`);
`grep -rn "MIGRATION_7_8" app/src` returns nothing. Commit:
`fix(T2.11): drop the duplicate no-op MIGRATION_7_8`.

### T2.12 — Password reset errors must go through `toAuthFailure`

**Bug:** `sendPasswordReset` is the only auth call whose `Result` carries the raw
Firebase exception, so the login screen shows Firebase's internal message instead of
the friendly mapped text.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AuthRepository.kt`**

- ANCHOR (unique):
  ```kotlin
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) { auth.sendPasswordResetEmail(email).await() }
    }
  ```
- After:
  ```kotlin
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) { auth.sendPasswordResetEmail(email).await() }
    }.recoverCatching { throw it.toAuthFailure() }
  ```

**Do NOT** change `AuthViewModel.resetPassword` (it already renders `e.message`, which
is now the mapped message).

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T2.12): map password-reset failures through toAuthFailure`.

### T2.13 — A failed Google sign-in must be visible

**Bug:** `MainActivity`'s `googleSignInLauncher` catch block only has a comment: when
the user cancels or the token is missing, nothing is shown — the screen just does
nothing. (`login_google_failed` is an existing-but-unused string resource; the other
auth errors are plain constants in `AuthViewModel`, so this fix follows that pattern.
T4.2 may remove the unused string.)

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AuthViewModel.kt`**

Edit 1 — new function before `clearMessages`.

- ANCHOR (unique):
  ```kotlin
    fun clearMessages() = _authState.update { it.copy(error = null, notice = null) }
  ```
- After:
  ```kotlin
    /** Google sign-in aborted at the launcher (canceled or no token); report it. */
    fun onGoogleSignInFailed() {
        _authState.update { it.copy(isBusy = false, error = GOOGLE_SIGN_IN_FAILED) }
    }

    fun clearMessages() = _authState.update { it.copy(error = null, notice = null) }
  ```

Edit 2 — companion constant.

- ANCHOR (unique):
  ```kotlin
    companion object {
        const val NOTICE_RESET_SENT = "Password reset email sent"
    }
  ```
- After:
  ```kotlin
    companion object {
        const val NOTICE_RESET_SENT = "Password reset email sent"
        const val GOOGLE_SIGN_IN_FAILED = "Google sign-in failed. Please try again."
    }
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/MainActivity.kt`**

Edit 3 — report the failure.

- ANCHOR (unique):
  ```kotlin
                    } catch (e: ApiException) {
                        // Google sign-in failed; error surfaced via authState.error in LoginScreen
                    }
  ```
- After:
  ```kotlin
                    } catch (e: ApiException) {
                        // Nothing else reports this failure: surface it through the auth
                        // state so LoginScreen renders the error banner.
                        authViewModel.onGoogleSignInFailed()
                    }
  ```

**Do NOT** change the launcher's success path or `signInWithGoogle`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "GOOGLE_SIGN_IN_FAILED" app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AuthViewModel.kt`
shows 2 lines. Commit:
`fix(T2.13): surface a failed Google sign-in through the auth state`.

### T2.14 — The admin report queue must distinguish "empty" from "failed"

**Bug:** `ReportRepository.pending` wraps its read in `remote { }.orEmpty()`, so a
network failure returns an empty list — identical to a genuinely empty queue. The
admin closes the screen believing nobody reported anything.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ReportRepository.kt`**

- ANCHOR (unique):
  ```kotlin
    suspend fun pending(limit: Long = PENDING_LIMIT): List<QuestionReport> =
        withContext(Dispatchers.IO) {
            remote {
                reports
                    .whereEqualTo("status", ReportStatus.OPEN.name)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toReportOrNull() }
            }.orEmpty().sortedByDescending { it.createdAtMs }
        }
  ```
- After:
  ```kotlin
    suspend fun pending(limit: Long = PENDING_LIMIT): List<QuestionReport> =
        withContext(Dispatchers.IO) {
            // remoteCall, not remote: an empty queue and a failed load must not look
            // the same. A network error throws so the admin sees an error message.
            remoteCall {
                reports
                    .whereEqualTo("status", ReportStatus.OPEN.name)
                    .limit(limit)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toReportOrNull() }
            }.sortedByDescending { it.createdAtMs }
        }
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/viewmodel/AdminViewModel.kt`**

- ANCHOR (unique):
  ```kotlin
    fun loadReports() {
        viewModelScope.launch {
            _uiState.update { it.copy(reportsLoading = true) }
            val loaded = runCatching { reportRepository.pending() }.getOrDefault(emptyList())
            _uiState.update { it.copy(reports = loaded, reportsLoading = false) }
        }
    }
  ```
- After:
  ```kotlin
    fun loadReports() {
        viewModelScope.launch {
            _uiState.update { it.copy(reportsLoading = true) }
            // pending() throws on failure (remoteCall); an empty queue and a failed
            // load must not look identical to the admin.
            runCatching { reportRepository.pending() }
                .onSuccess { loaded ->
                    _uiState.update { it.copy(reports = loaded, reportsLoading = false) }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            reports = emptyList(),
                            reportsLoading = false,
                            error = "Could not load the report queue. Check your connection and try again."
                        )
                    }
                }
        }
    }
  ```

**Do NOT** touch `setStatus`/`closeReport` (already correct) or `AdminUiState`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "remote {" app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ReportRepository.kt`
returns nothing. Commit:
`fix(T2.14): surface report-queue load failures instead of showing an empty queue`.

### T2.15 — OPTIONAL: gate `syncCatalogue` per launch (SKIP by default)

**Status:** SKIP by default (log `SKIPPED (FLAGGED)`). `HomeViewModel.init` calls
`contentRepository.syncCatalogue()` on every cold start — a full exams+tests re-read.
Gating it (sync only when the catalogue is empty or older than N hours) requires a new
persisted "last synced" timestamp — a design decision (SharedPreferences vs DataStore)
that must not be improvised by an executor. If the user approves, STOP and ask which
storage to use before implementing.

---

## P3 — UI behavior & localization

### T3.1 — Exams filter chips must scroll instead of overflowing

**Bug:** The four category chips sit in a plain `Row`; on narrow screens the
CURRENT_AFFAIRS chip is cut off with no way to reach it.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ExamsScreen.kt`**

Edit 1 — add the two imports (before the layout imports; `f.../horizontalScroll` sorts
before `f.../layout`).

- ANCHOR (unique): `import androidx.compose.foundation.layout.Arrangement`
- After: (no change to that line) — insert BEFORE it:
  ```kotlin
  import androidx.compose.foundation.horizontalScroll
  import androidx.compose.foundation.rememberScrollState
  ```

Edit 2 — make the chip row scrollable.

- ANCHOR (unique):
  ```kotlin
                        androidx.compose.foundation.layout.Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
  ```
- After:
  ```kotlin
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
  ```

**Do NOT** touch the four `FilterChip`s, the `Column` wrapper, or the search field.
(`Modifier` is already imported in this file.)

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "horizontalScroll" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ExamsScreen.kt`
returns 2 lines. Commit: `fix(T3.1): make the exam filter chips horizontally scrollable`.

### T3.2 — History's "Average score" tile must not be labeled "Accuracy"

**Bug:** The history stat tile shows `averagePercent` but labels it with
`home_stat_accuracy` ("Accuracy"). Accuracy means correct-of-attempted; averagePercent
is mean score across attempts. The label is wrong for its data.

**File 1: `app/src/main/res/values/strings.xml`** — add a new key.

- ANCHOR (unique): `    <string name="history_study_time">Study time</string>`
- After:
  ```xml
    <string name="history_avg_score">Avg. score</string>
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/HistoryScreen.kt`**

- ANCHOR (unique):
  ```kotlin
                        StatTile(
                            value = "${state.stats.averagePercent}%",
                            label = stringResource(R.string.home_stat_accuracy),
                            modifier = Modifier.weight(1f)
                        )
  ```
- After:
  ```kotlin
                        StatTile(
                            value = "${state.stats.averagePercent}%",
                            label = stringResource(R.string.history_avg_score),
                            modifier = Modifier.weight(1f)
                        )
  ```

**Do NOT** touch the other two tiles or `home_stat_accuracy` itself (HomeScreen uses it
correctly).

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -rn "history_avg_score" app/src/main` returns the strings.xml line and the
HistoryScreen line. Commit: `fix(T3.2): label the average-score tile correctly`.

### T3.3 — The daily quiz card must not show a duration for untimed quizzes

**Bug:** `HomeScreen`'s DailyQuizCard always formats
`R.string.home_daily_meta` = `"%1$d questions • %2$d min"` with
`daily.durationMinutes`, even when `daily.timed == false` — untimed daily quizzes show
a nonsense "0 min" (or whatever the publish pipeline stored).

**File 1: `app/src/main/res/values/strings.xml`** — add a new key next to the existing
daily meta string.

- ANCHOR (unique): `    <string name="home_daily_meta">%1$d questions • %2$d min</string>`
- After:
  ```xml
    <string name="home_daily_meta_untimed">%1$d questions • Untimed</string>
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/HomeScreen.kt`**

- ANCHOR (unique):
  ```kotlin
                DailyQuizCard(
                    title = daily.title,
                    subtitle = stringResource(
                        R.string.home_daily_meta,
                        daily.questionCount,
                        daily.durationMinutes
                    ),
                    onClick = { onOpenTest(daily.id) }
                )
  ```
- After:
  ```kotlin
                DailyQuizCard(
                    title = daily.title,
                    subtitle = stringResource(
                        if (daily.timed) R.string.home_daily_meta
                        else R.string.home_daily_meta_untimed,
                        daily.questionCount,
                        daily.durationMinutes
                    ),
                    onClick = { onOpenTest(daily.id) }
                )
  ```
  (The unused `%2$d` placeholder in the untimed string is harmless and keeps the call
  site to a single `stringResource` expression.)

**Do NOT** touch `ContinueCard`, `SavedQuestionsCard`, or `HomeViewModel`.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "home_daily_meta_untimed" app/src/main/res/values/strings.xml` returns 1 line.
Commit: `fix(T3.3): label untimed daily quizzes as untimed`.

### T3.4 — The palette legend's "Not seen" dot must actually draw a border

**Bug:** `LegendDot(bordered = true)` draws `Color.Transparent` over the dot —
visually identical to the plain visited dot above it. The intent (an outlined empty
circle) was never implemented.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`**

Edit 1 — import.

- ANCHOR (unique): `import androidx.compose.foundation.BorderStroke`
- After it, add: `import androidx.compose.foundation.border`

Edit 2 — the bordered branch.

- ANCHOR (unique):
  ```kotlin
                .then(
                    if (bordered) Modifier
                        .background(Color.Transparent)
                    else Modifier
                )
  ```
- After:
  ```kotlin
                .then(
                    if (bordered) Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    ) else Modifier
                )
  ```

**Do NOT** touch the `background(color = color, ...)` line (the four in-use dots keep
their fill), the `CircleShape` import (already present), or the legend row above.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "Color.Transparent" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`
returns only non-LegendDot usages (LegendDot's must be gone). Commit:
`fix(T3.4): draw a real outline for the unseen legend dot`.

### T3.5 — A question may have a formula AND an image; render both

**Bug:** All three review surfaces use an exclusive if/else between `QuestionLatex`
and `QuestionImage`, so a question with both a formula and an illustration loses the
image in the player, in results, and in bookmarks. `QuestionImage` early-returns on an
empty URL, so calling it unconditionally is safe.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`**

- ANCHOR (unique):
  ```kotlin
            if (question.formulaDisplay.isNotBlank() || question.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = question.latexFormula,
                    displayFormula = question.formulaDisplay,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            } else {
                QuestionImage(
                    imageUrl = question.imageUrl,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
  ```
- After:
  ```kotlin
            if (question.formulaDisplay.isNotBlank() || question.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = question.latexFormula,
                    displayFormula = question.formulaDisplay,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            // A question may carry a formula and an illustration together; render both.
            // QuestionImage early-returns on an empty URL.
            QuestionImage(
                imageUrl = question.imageUrl,
                modifier = Modifier.padding(bottom = 16.dp)
            )
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ResultScreen.kt`**

- ANCHOR (unique):
  ```kotlin
            if (question.formulaDisplay.isNotBlank() || question.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = question.latexFormula,
                    displayFormula = question.formulaDisplay,
                    modifier = Modifier.padding(top = 10.dp)
                )
            } else {
                QuestionImage(
                    imageUrl = question.imageUrl,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
  ```
- After: same transformation (keep the `QuestionLatex` block, drop `} else {`/`}` and
  the `if`'s closing brace around the image, add the same two-line comment, leaving
  the image call unconditional with its existing `top = 10.dp` padding).

**File 3: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/BookmarksScreen.kt`**

- ANCHOR (unique):
  ```kotlin
            if (bookmark.formulaDisplay.isNotBlank() || bookmark.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = bookmark.latexFormula,
                    displayFormula = bookmark.formulaDisplay,
                    modifier = Modifier.padding(top = 10.dp)
                )
            } else {
                QuestionImage(
                    imageUrl = bookmark.imageUrl,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
  ```
- After: same transformation with the `bookmark.*` fields kept as-is.

**Do NOT** touch `QuestionLatex`, `QuestionImage`, or the option lists below each
block.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "} else {" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ResultScreen.kt app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/BookmarksScreen.kt app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt | grep -i "question" || echo OK`
must print OK. Commit:
`fix(T3.5): render both the formula and the image on review surfaces`.

### T3.6 — Option rows must be radio buttons to accessibility services

**Bug:** `OptionRow` is a tappable `Surface` with no semantics: TalkBack reads each
option as plain text with no selection state and no role. The radio-group semantics of
a multiple-choice list are missing.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`**

Edit 1 — add three imports after `androidx.compose.foundation.clickable`.

- ANCHOR (unique — STOP if missing):
  ```kotlin
  import androidx.compose.foundation.clickable
  ```
- After it, add:
  ```kotlin
  import androidx.compose.ui.semantics.Role
  import androidx.compose.ui.semantics.selected
  import androidx.compose.ui.semantics.semantics
  ```

Edit 2 — the modifier chain.

- ANCHOR (unique):
  ```kotlin
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
  ```
- After:
  ```kotlin
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { selected = state == OptionState.SELECTED }
    ) {
  ```

**Do NOT** touch the rest of `OptionRow` (colors, letter badge, check icon) or the
call sites. `OptionState.CORRECT` rows stay selectable-marked only visually.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "Role.RadioButton" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/PlayerScreen.kt`
returns 1 line. Commit: `fix(T3.6): expose player options as selectable radio buttons`.

### T3.7 — The result screen's tabs must not scroll away

**Bug:** The `TabRow` lives inside the LazyColumn's first item, so it scrolls off with
the header — browsing long solution lists leaves the user staring at content with no
visible way to switch back, and no indicator of the active tab.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ResultScreen.kt`**

- ANCHOR (unique — the whole block from the LazyColumn open through the first item's
  close):
  ```kotlin
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            item {
                ResultHeader(attempt)
                TabRow(
                    selectedTabIndex = tab,
                    modifier = Modifier.padding(top = 16.dp)
                ) {
                    Tab(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        text = { Text(stringResource(R.string.result_tab_summary)) }
                    )
                    Tab(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        text = { Text(stringResource(R.string.result_tab_analysis)) }
                    )
                    Tab(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        text = { Text(stringResource(R.string.result_tab_solutions)) }
                    )
                }
            }
  ```
- After:
  ```kotlin
        // Pinned above the scroll: inside the LazyColumn the TabRow scrolled away with
        // the header, so long solution lists left no visible tab bar or active tab.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            ResultHeader(attempt)
            TabRow(
                selectedTabIndex = tab,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(stringResource(R.string.result_tab_summary)) }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.result_tab_analysis)) }
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(stringResource(R.string.result_tab_solutions)) }
                )
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
  ```

**Do NOT** touch the `when (tab)` body, `rememberSaveable { mutableIntStateOf(0) }`,
`ResultHeader`, or the Column wrapper. The LazyColumn keeps its `contentPadding`
(list items still get the 20.dp side insets; the pinned block now applies its own).

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "TabRow" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ResultScreen.kt`
shows the TabRow line BEFORE the LazyColumn line. Commit:
`fix(T3.7): pin the result screen's header and tab row above the list`.

### T3.8 — rememberSaveable where state must survive rotation; plain remember for secrets

Five independent one-line edits. All in `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/`.

1. **`AdminScreen.kt`** (the import panel — pasted/loaded JSON and its name vanish on
   rotation, losing minutes of work):
   - ANCHOR (unique):
     ```kotlin
    var importText by remember { mutableStateOf("") }
    var importName by remember { mutableStateOf("") }
     ```
   - After:
     ```kotlin
    var importText by rememberSaveable { mutableStateOf("") }
    var importName by rememberSaveable { mutableStateOf("") }
     ```
   (`rememberSaveable` is already imported in this file.)

2. **`TestDetailScreen.kt`** (the restart-confirm dialog's pending mode dies on
   rotation):
   - ANCHOR (unique):
     ```kotlin
    var pendingRestart by remember { mutableStateOf<TestMode?>(null) }
     ```
   - After:
     ```kotlin
    var pendingRestart by rememberSaveable { mutableStateOf<TestMode?>(null) }
     ```
   (If `rememberSaveable` is not imported in this file, add
   `import androidx.compose.runtime.saveable.rememberSaveable` after
   `import androidx.compose.runtime.remember`.)

3. **`ProfileScreen.kt` EditNameDialog** (half-typed names die on rotation):
   - ANCHOR (unique):
     ```kotlin
    var name by remember { mutableStateOf(initialName) }
    var alias by remember { mutableStateOf(initialAlias) }
     ```
   - After:
     ```kotlin
    var name by rememberSaveable { mutableStateOf(initialName) }
    var alias by rememberSaveable { mutableStateOf(initialAlias) }
     ```

4. **`LoginScreen.kt`** — the PASSWORD field is the opposite case: `rememberSaveable`
   persists the raw password into the instance-state bundle on every keystroke.
   - ANCHOR (unique):
     ```kotlin
    var password by rememberSaveable { mutableStateOf("") }
     ```
   - After:
     ```kotlin
    // Plain remember: a password must never be written to the saved-instance-state
    // bundle. The field is cleared on rotation, which is the safe behavior.
    var password by remember { mutableStateOf("") }
     ```
   (Leave `name`, `email`, `isSignUp`, `passwordVisible` as they are.)

5. **`ProfileScreen.kt` DeleteAccountDialog** — same password rule.
   - ANCHOR (unique):
     ```kotlin
    var password by rememberSaveable { mutableStateOf("") }
     ```
   - After:
     ```kotlin
    // Plain remember: a password must never be written to the saved-instance-state
    // bundle.
    var password by remember { mutableStateOf("") }
     ```

**Do NOT** change any other `remember`/`rememberSaveable` in these files.

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -n "password by remember" app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/LoginScreen.kt app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/ProfileScreen.kt`
shows plain `remember` in both; the AdminScreen/TestDetail/Profile name fields show
`rememberSaveable`. Commit: `fix(T3.8): keep dialog state across rotation, keep passwords out of the state bundle`.

### T3.9 — The starter-content description must say 187, not 155

**Bug:** `admin_starter_desc` promises "the bundled 155-question sample bank" but the
bundled packs contain 187 questions (school + competitive + current affairs), and the
publish flow pushes all three.

**File: `app/src/main/res/values/strings.xml`**

- ANCHOR (unique):
  ```xml
    <string name="admin_starter_desc">Publish the bundled 155-question sample bank to Firestore so every device can sync it. Run this once; importing the same pack again is safe.</string>
  ```
- After:
  ```xml
    <string name="admin_starter_desc">Publish the bundled 187-question sample bank to Firestore so every device can sync it. Run this once; importing the same pack again is safe.</string>
  ```

**STOP rule:** before editing, run
`node -e "const fs=require('fs');const a=JSON.parse(fs.readFileSync('app/src/main/assets/sample_content_school.json'));const b=JSON.parse(fs.readFileSync('app/src/main/assets/sample_content_competitive.json'));const c=JSON.parse(fs.readFileSync('app/src/main/assets/current_affairs_2026.json'));const n=p=>p.questions.length;console.log(n(a)+n(b)+n(c))"`
— it must print 187. If it prints a different number, use THAT number in the string
instead of 187 (and note the number in the log).

**Verify:** `grep -n "187-question" app/src/main/res/values/strings.xml`. Commit:
`fix(T3.9): correct the starter content description to the real question count`.

### T3.10 — Localize dates, durations, and test-type/mode labels (no more hardcoded English)

**Bug:** `formatShortDate` hardcodes "Today"/"Yesterday"; `durationLabel` hardcodes
"min"/"Untimed"; `TestType.label` hardcodes English names; two screens render
`mode.name.lowercase()` ("practice"/"exam") as visible text. None survive the Hindi
switch.

**Design:** the three helpers move to composable-scope functions backed by string
resources. Both current callers of `formatShortDate` (HistoryScreen:121,
HomeScreen:246) are already inside composables, so their code compiles unchanged once
the signature is `@Composable`. `negativeLabel()` stays untouched — it is dead code
that task T4.1 removes.

**File 1: `app/src/main/res/values/strings.xml`** — add 11 keys after the daily-meta
strings.

- ANCHOR (unique, added by T3.3 — STOP if missing, do T3.3 first):
  ```xml
    <string name="home_daily_meta_untimed">%1$d questions • Untimed</string>
  ```
- After:
  ```xml
    <string name="date_today">Today</string>
    <string name="date_yesterday">Yesterday</string>
    <string name="duration_minutes">%1$d min</string>
    <string name="duration_untimed">Untimed</string>
    <string name="mode_practice">Practice</string>
    <string name="mode_exam">Exam</string>
    <string name="test_type_full_mock">Full mock</string>
    <string name="test_type_sectional">Sectional</string>
    <string name="test_type_previous_year">PYQ pattern</string>
    <string name="test_type_daily_quiz">Daily quiz</string>
    <string name="test_type_practice">Practice</string>
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/Formatting.kt`**

Edit 1 — imports. The file currently imports only `Test` from the app package.

- ANCHOR (unique):
  ```kotlin
  import me.shutterspeedlabs.prayasnow.data.Test
  ```
- After:
  ```kotlin
  import androidx.compose.runtime.Composable
  import androidx.compose.ui.res.stringResource
  import me.shutterspeedlabs.prayasnow.R
  import me.shutterspeedlabs.prayasnow.data.TestMode
  ```

Edit 2 — `formatShortDate` becomes composable.

- ANCHOR (unique):
  ```kotlin
  fun formatShortDate(epochMs: Long): String {
      val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
      val today = LocalDate.now()
      return when {
          date == today -> "Today"
          date == today.minusDays(1) -> "Yesterday"
          else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
      }
  }
  ```
- After:
  ```kotlin
  @Composable
  fun formatShortDate(epochMs: Long): String {
      val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
      val today = LocalDate.now()
      return when {
          date == today -> stringResource(R.string.date_today)
          date == today.minusDays(1) -> stringResource(R.string.date_yesterday)
          else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
      }
  }
  ```

Edit 3 — `durationLabel` becomes composable.

- ANCHOR (unique): `fun Test.durationLabel(): String = if (timed) "${durationMinutes} min" else "Untimed"`
- After:
  ```kotlin
  @Composable
  fun Test.durationLabel(): String =
      if (timed) stringResource(R.string.duration_minutes, durationMinutes)
      else stringResource(R.string.duration_untimed)

  @Composable
  fun TestMode.label(): String = stringResource(
      if (this == TestMode.EXAM) R.string.mode_exam else R.string.mode_practice
  )

  @Composable
  fun TestType.label(): String = stringResource(
      when (this) {
          TestType.FULL_MOCK -> R.string.test_type_full_mock
          TestType.SECTIONAL -> R.string.test_type_sectional
          TestType.PREVIOUS_YEAR -> R.string.test_type_previous_year
          TestType.DAILY_QUIZ -> R.string.test_type_daily_quiz
          TestType.PRACTICE -> R.string.test_type_practice
      }
  )
  ```

**File 3: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/TestContent.kt`** —
delete the hardcoded property (the extensions in Formatting.kt replace it).

- ANCHOR (unique):
  ```kotlin
    val label: String
        get() = when (this) {
            FULL_MOCK -> "Full mock"
            SECTIONAL -> "Sectional"
            PREVIOUS_YEAR -> "PYQ pattern"
            DAILY_QUIZ -> "Daily quiz"
            PRACTICE -> "Practice"
        }

  ```
- After: (delete — empty)

**File 4: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/components/AppComponents.kt`**

Edit 4 — import the new extension (next to the existing durationLabel import).

- ANCHOR (unique): `import me.shutterspeedlabs.prayasnow.ui.durationLabel`
- After it, add: `import me.shutterspeedlabs.prayasnow.ui.label`

No further edit in this file: the old `TestType.label` call site (~line 458) compiles
unchanged against the extension (same simple name, receiver type decides).

**File 5: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/AdminScreen.kt`**

- ANCHOR (unique): `import me.shutterspeedlabs.prayasnow.ui.durationLabel`
  (STOP if absent — locate the existing `me.shutterspeedlabs.prayasnow.ui.*` import
  block instead and add `import me.shutterspeedlabs.prayasnow.ui.label` there.)
- After it: `import me.shutterspeedlabs.prayasnow.ui.label`

**File 6: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/HomeScreen.kt`**

Edit 6 — the recent-attempt meta line (line ~246).

- ANCHOR (unique):
  ```kotlin
                    meta = "${formatShortDate(attempt.submittedAtMs)} • ${attempt.mode.name.lowercase()}",
  ```
- After:
  ```kotlin
                    meta = "${formatShortDate(attempt.submittedAtMs)} • ${attempt.mode.label()}",
  ```
  and add `import me.shutterspeedlabs.prayasnow.ui.label` next to the existing
  `import me.shutterspeedlabs.prayasnow.ui.formatShortDate`.

**File 7: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/screens/TestDetailScreen.kt`**

Edit 7 — the resume meta (line ~225).

- ANCHOR (unique):
  ```kotlin
                                R.string.test_resume_meta,
                                session.answeredCount,
                                session.mode.name.lowercase()
  ```
- After:
  ```kotlin
                                R.string.test_resume_meta,
                                session.answeredCount,
                                session.mode.label()
  ```
  and add `import me.shutterspeedlabs.prayasnow.ui.label` next to the existing
  `me.shutterspeedlabs.prayasnow.ui.*` imports.

**STOP rule (mandatory):** after all edits run:
`grep -rn '"Today"\|"Yesterday"\|"Full mock"\|"Sectional"\|"PYQ pattern"\|"Daily quiz"\|"Untimed"\|name.lowercase()' app/src/main/java`
It must return ONLY `AppNavigation.kt` line 58 (`"player/.../${mode.name.lowercase()}"`)
— that is a ROUTE PATH and must stay a plain enum name. Any other hit means a
hardcoded English string survived: STOP, fix or report.

**Verify:** `./gradlew :app:compileDebugKotlin`; HistoryScreen compiles unchanged
(`formatShortDate` stays a plain call in composable scope). Commit:
`fix(T3.10): localize dates, durations, and test-type and mode labels`.

### T3.11 — Add the missing Hindi strings (89 keys)

**Bug:** `values-hi/strings.xml` is missing 89 keys that exist in English (verified
2026-11 by diffing both files: EN 332 keys, HI 243). Every missing key falls back to
English when the app language is Hindi, so the admin panel, the question-image form,
the privacy screen, and the report triage all show English text.

This task appends ONE block with every missing key, translated. It also covers the
keys added earlier in this phase (`history_avg_score`, `home_daily_meta_untimed`,
`date_today`, `date_yesterday`, `duration_minutes`, `duration_untimed`,
`mode_practice`, `mode_exam`, `test_type_*`).

Note: `admin_reports_status_open/resolved/dismissed` are translated here but are
REMOVED from the English file later by T4.2 (they are becoming unused). Leave the
Hindi entries in place — unused translations are harmless, and removing them would
resurface a gap if T4.2 is ever reverted.

**File: `app/src/main/res/values-hi/strings.xml`**

- ANCHOR (unique): `</resources>`
- Insert the following block BEFORE it (keep the file's 4-space indentation; the
  multi-line `privacy_policy_body` must be raw text exactly like the English one —
  continuation lines start at column 0, blank lines between sections):

```xml
    <string name="player_chapter_label">अध्याय: %1$s</string>
    <string name="question_image_url">चित्र URL</string>
    <string name="question_image_url_hint">https://example.com/image.png</string>
    <string name="question_image_url_invalid">चित्र का URL http:// या https:// से शुरू होना चाहिए।</string>
    <string name="history_avg_score">औसत स्कोर</string>
    <string name="home_daily_meta_untimed">%1$d प्रश्न • बिना समय</string>
    <string name="date_today">आज</string>
    <string name="date_yesterday">कल</string>
    <string name="duration_minutes">%1$d मिनट</string>
    <string name="duration_untimed">बिना समय</string>
    <string name="mode_practice">अभ्यास</string>
    <string name="mode_exam">परीक्षा</string>
    <string name="test_type_full_mock">फ़ुल मॉक</string>
    <string name="test_type_sectional">सेक्शनल</string>
    <string name="test_type_previous_year">PYQ पैटर्न</string>
    <string name="test_type_daily_quiz">डेली क्विज़</string>
    <string name="test_type_practice">अभ्यास</string>
    <string name="privacy_policy_body">PrayasNow वस्तुनिष्ठ परीक्षाओं की तैयारी के लिए एक अभ्यास ऐप है। यह नीति बताती है कि ऐप कौन-सा डेटा इकट्ठा करता है और उसे कैसे संभाला जाता है।

हम कौन-सा डेटा इकट्ठा करते हैं
• खाता विवरण: आपका नाम, ईमेल पता, और Google से साइन इन करने पर आपकी प्रोफ़ाइल फ़ोटो का URL।
• अभ्यास डेटा: आपके द्वारा दिए गए टेस्ट, उत्तर, स्कोर, सेव किए गए प्रश्न और बिताया गया समय।
• डिवाइस डेटा: Firebase सेवाएँ बुनियादी डायग्नोस्टिक्स और ऐप इंस्टेंस पहचानकर्ता रिकॉर्ड कर सकती हैं।

डेटा का उपयोग कैसे होता है
आपका डेटा केवल आपको साइन इन कराने, आपकी प्रगति सिंक करने, आपका इतिहास और आँकड़े दिखाने, और ऐप चलाने के लिए उपयोग होता है। हम व्यक्तिगत डेटा नहीं बेचते और विज्ञापन नहीं दिखाते।

डेटा कहाँ संग्रहित होता है
खाता और अभ्यास डेटा Google Firebase (Authentication और Cloud Firestore) में संग्रहित होता है। ऐप ऑफ़लाइन भी चले, इसके लिए आपके अभ्यास डेटा की एक प्रति आपके डिवाइस पर रखी जाती है।

अपना डेटा मिटाना
आप प्रोफ़ाइल से खाता हटा सकते हैं — खाता हटाएँ। इससे आपकी प्रोफ़ाइल, टेस्ट इतिहास, सेव किए गए प्रश्न और लंबित ऑफ़लाइन राइट, सर्वर और डिवाइस दोनों से हट जाते हैं।

बच्चे
13 साल से कम उम्र के छात्र ऐप का उपयोग माता-पिता, अभिभावक या शिक्षक की सहमति से करें।

संपर्क
गोपनीयता से जुड़े प्रश्नों के लिए shutterspeedlabs@gmail.com पर संपर्क करें।</string>
    <string name="admin_title">एडमिन पैनल</string>
    <string name="admin_access_required">एडमिन एक्सेस आवश्यक है</string>
    <string name="admin_access_explanation">यह खाता एडमिन नहीं है। एक्सेस ऐप की सेटिंग से नहीं, बल्कि admins/{uid} डॉक्यूमेंट से मिलता है।</string>
    <string name="admin_go_back">वापस जाएँ</string>
    <string name="admin_tab_content">कंटेंट</string>
    <string name="admin_tab_import">इंपोर्ट</string>
    <string name="admin_exams_count">परीक्षाएँ (%1$d)</string>
    <string name="admin_add_exam">परीक्षा जोड़ें</string>
    <string name="admin_edit_exam">परीक्षा संपादित करें</string>
    <string name="admin_no_exams">अभी कोई परीक्षा नहीं है। एक जोड़ें या JSON पैक इंपोर्ट करें।</string>
    <string name="admin_tests_in_exam">%1$s में टेस्ट (%2$d)</string>
    <string name="admin_add_test">टेस्ट जोड़ें</string>
    <string name="admin_edit_test">टेस्ट संपादित करें</string>
    <string name="admin_no_tests">इस परीक्षा में अभी कोई टेस्ट नहीं है।</string>
    <string name="admin_questions_in_test">%1$s में प्रश्न (%2$d)</string>
    <string name="admin_add_question">प्रश्न जोड़ें</string>
    <string name="admin_edit_question">प्रश्न संपादित करें</string>
    <string name="admin_no_questions">इस टेस्ट में कोई सक्रिय प्रश्न नहीं है।</string>
    <string name="admin_inactive">निष्क्रिय</string>
    <string name="admin_deactivate_exam_cd">परीक्षा निष्क्रिय करें</string>
    <string name="admin_deactivate_test_cd">टेस्ट निष्क्रिय करें</string>
    <string name="admin_remove_question_cd">प्रश्न हटाएँ</string>
    <string name="admin_exam_meta">%1$s • %2$s • %3$s</string>
    <string name="admin_test_meta">" • %1$d प्रश्न • %2$s"</string>
    <string name="admin_answer_meta">उत्तर: %1$s • %2$s</string>
    <string name="admin_deactivate_exam_title">परीक्षा निष्क्रिय करें?</string>
    <string name="admin_deactivate_exam_message">\"%1$s\" और उसके टेस्ट छात्रों से छिप जाएँगे। कुछ भी स्थायी रूप से नहीं हटाया जाता।</string>
    <string name="admin_deactivate_test_title">टेस्ट निष्क्रिय करें?</string>
    <string name="admin_deactivate_test_message">\"%1$s\" छिप जाएगा। पहले के प्रयास सुरक्षित रहते हैं।</string>
    <string name="admin_deactivate">निष्क्रिय करें</string>
    <string name="admin_remove_question_title">प्रश्न हटाएँ?</string>
    <string name="admin_remove_question_message">प्रश्न नए प्रयासों में नहीं दिखेगा। पुराने प्रयासों का स्नैपशॉट सुरक्षित रहता है।</string>
    <string name="admin_remove">हटाएँ</string>
    <string name="admin_bulk_import">बल्क इंपोर्ट</string>
    <string name="admin_bulk_import_desc">परीक्षाओं, टेस्ट और प्रश्नों वाला JSON पैक चुनें। समान id मौजूदा कंटेंट को अपडेट करती है, इसलिए दोबारा इंपोर्ट करने से कुछ दोहराया नहीं जाता।</string>
    <string name="admin_choose_file">JSON फ़ाइल चुनें</string>
    <string name="admin_chars_loaded">%1$d अक्षर लोड हुए</string>
    <string name="admin_import_button">Firestore में इंपोर्ट करें</string>
    <string name="admin_problems_found">समस्याएँ मिलीं</string>
    <string name="admin_error_bullet">• %1$s</string>
    <string name="admin_starter_content">स्टार्टर कंटेंट</string>
    <string name="admin_starter_desc">बंडल किए गए 187 प्रश्नों के सैंपल बैंक को Firestore पर प्रकाशित करें ताकि हर डिवाइस उसे सिंक कर सके। इसे एक बार चलाएँ; वही पैक दोबारा इंपोर्ट करना सुरक्षित है।</string>
    <string name="admin_publish_starter">स्टार्टर कंटेंट प्रकाशित करें</string>
    <string name="admin_exam_name">परीक्षा का नाम</string>
    <string name="admin_short_name">संक्षिप्त नाम</string>
    <string name="admin_group">समूह (जैसे CBSE, UPSC)</string>
    <string name="admin_description">विवरण</string>
    <string name="admin_id_label">ID: %1$s</string>
    <string name="admin_test_title">टेस्ट का शीर्षक</string>
    <string name="admin_type">प्रकार</string>
    <string name="admin_minutes">मिनट (0 = बिना समय)</string>
    <string name="admin_negative_percent">ऋणात्मक %</string>
    <string name="admin_section_name">सेक्शन का नाम</string>
    <string name="admin_question_label">प्रश्न</string>
    <string name="admin_options_hint">विकल्प — सही विकल्प चुनें</string>
    <string name="admin_option_number">विकल्प %1$d</string>
    <string name="admin_remove_option">विकल्प हटाएँ</string>
    <string name="admin_add_option">विकल्प जोड़ें</string>
    <string name="admin_explanation">व्याख्या</string>
    <string name="admin_topic">विषय</string>
    <string name="admin_points">अंक</string>
    <string name="admin_ref_source_type">संदर्भ स्रोत</string>
    <string name="admin_ref_source">किताब, बोर्ड या परीक्षा</string>
    <string name="admin_ref_detail">अध्याय, सेक्शन या पेपर</string>
    <string name="admin_ref_locator">पृष्ठ या प्रश्न संख्या</string>
    <string name="admin_ref_year">वर्ष</string>
    <string name="admin_ref_url">लिंक</string>
    <string name="ref_source_ncert">NCERT</string>
    <string name="ref_source_previous_year">पिछला वर्ष</string>
    <string name="ref_source_book">किताब</string>
    <string name="ref_source_web">वेब</string>
    <string name="ref_source_authored">स्वरचित</string>
    <string name="admin_reports_title">रिपोर्ट किए गए प्रश्न</string>
    <string name="admin_reports_empty">समीक्षा के लिए कुछ भी लंबित नहीं है।</string>
    <string name="admin_reports_status_open">लंबित</string>
    <string name="admin_reports_status_resolved">हल किया गया</string>
    <string name="admin_reports_status_dismissed">खारिज</string>
    <string name="admin_report_question_label">प्रश्न</string>
    <string name="admin_report_answer_label">चिह्नित उत्तर</string>
    <string name="admin_report_comment_label">उपयोगकर्ता ने क्या कहा</string>
    <string name="admin_report_no_comment">कोई विवरण नहीं दिया गया।</string>
    <string name="admin_report_resolve">हल किया गया चिह्नित करें</string>
    <string name="admin_report_dismiss">खारिज करें</string>
    <string name="admin_ref_date">घटना की तारीख (yyyy-MM-dd)</string>
```

**Escaping rules (STOP if violated):** every `\"` sequence in the two deactivate
messages must be preserved exactly; the values above contain no bare `'` or `&`, so
no further escaping is needed. If you alter any value, it must not introduce an
unescaped `'`, `"` (except the deliberate `\"` pairs and the quoted
`admin_test_meta`), or `&`.

**Verify:**
1. Re-run the EN-vs-HI diff — it must report `missing: 0`:
   ```bash
   python3 -c "
   import xml.etree.ElementTree as ET
   en = ET.parse('app/src/main/res/values/strings.xml').getroot()
   hi = ET.parse('app/src/main/res/values-hi/strings.xml').getroot()
   en_keys = {s.get('name') for s in en.findall('string')}
   hi_keys = {s.get('name') for s in hi.findall('string')}
   print('missing:', len(en_keys - hi_keys))
   "
   ```
2. Resource link check: `./gradlew :app:processDebugResources` (if that task does not
   exist, use `./gradlew :app:assembleDebug`).

**STOP rules:** if the diff still reports missing keys, add only those keys (same
style) and re-verify; if AAPT/resource linking fails with a formatting error, fix the
escaping and re-run — never comment entries out.

**Commit:** `fix(T3.11): add the missing Hindi translations (89 keys)`.

---

## P4 — Cleanup (dead code, stale files, stale docs)

### T4.1 — Remove dead APIs (and ONLY these)

All five symbols below have ZERO callers outside their own definitions (grep-verified).
Run each grep yourself before deleting — a hit means STOP and report.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/ContentRepository.kt`**

- ANCHOR (unique):
  ```kotlin
    val practiceTests: Flow<List<Test>> =
        dao.practiceTestsFlow().map { rows -> rows.map { it.toModel() } }

  ```
- After: (delete — empty)

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`** (two deletions)

- ANCHOR (unique):
  ```kotlin
    @Query(
        "SELECT * FROM cached_tests WHERE type IN ('PRACTICE', 'DAILY_QUIZ') " +
            "AND isActive = 1 AND isPublished = 1 ORDER BY sortOrder ASC, title ASC"
    )
    fun practiceTestsFlow(): Flow<List<CachedTest>>

  ```
- After: (delete — empty)

- ANCHOR (unique):
  ```kotlin
    @Query("DELETE FROM sessions WHERE uid = :uid AND testId = :testId AND state = :state")
    suspend fun deleteSessionIfState(uid: String, testId: String, state: String)

  ```
- After: (delete — empty)

Also delete the now-orphaned single-bookmark read (its ONLY caller was `isBookmarked`,
removed below). FIRST run:
`grep -rn "userData.bookmark(" app/src/main/java` — it must return ONLY the
AttemptRepository line being deleted in this task. If anything else calls it, SKIP this
sixth deletion and note it in the log.

- ANCHOR (unique):
  ```kotlin
    @Query("SELECT * FROM bookmarks WHERE uid = :uid AND questionId = :questionId")
    suspend fun bookmark(uid: String, questionId: String): CachedBookmark?

  ```
  (If the query line differs slightly, use the two-line block ending in
  `suspend fun bookmark(uid: String, questionId: String): CachedBookmark?` — it is
  unique by signature.)
- After: (delete — empty)

**File 3: `app/src/main/java/me/shutterspeedlabs/prayasnow/repository/AttemptRepository.kt`** (two deletions)

- ANCHOR (unique):
  ```kotlin
    suspend fun isBookmarked(uid: String, questionId: String): Boolean =
        withContext(Dispatchers.IO) { userData.bookmark(uid, questionId) != null }

  ```
- After: (delete — empty)

- ANCHOR (unique):
  ```kotlin
    suspend fun clearLocalUserData(uid: String) = withContext(Dispatchers.IO) {
        database.withTransaction {
            userData.clearSessions(uid)
            userData.clearAttempts(uid)
            userData.clearBookmarks(uid)
            database.outboxDao().clear(uid)
        }
    }

  ```
- After: (delete — empty)
  (The underlying `clearSessions`/`clearAttempts`/`clearBookmarks` DAO queries stay —
  they are out of scope here.)

**File 4: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/Formatting.kt`**

- ANCHOR (unique):
  ```kotlin
  fun Test.negativeLabel(): String =
      if (hasNegativeMarking) "-${negativeMarkingPercent}% marking" else "No negative marking"
  ```
- After: (delete — empty)

**File 5: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/components/AppComponents.kt`**

- ANCHOR (unique): `import me.shutterspeedlabs.prayasnow.ui.negativeLabel`
- After: (delete — empty)

**Do NOT remove** `attemptsForTest`/`attemptsForTestFlow` — task T2.7 uses them
(verify: `grep -rn "attemptsForTest" app/src/main/java` must show the
TestDetailViewModel call added by T2.7).

**Verify:** `./gradlew :app:compileDebugKotlin`;
`grep -rn "practiceTests\|isBookmarked\|clearLocalUserData\|deleteSessionIfState\|negativeLabel" app/src/main/java`
returns nothing. Commit: `fix(T4.1): remove dead repository, DAO and formatting APIs`.

### T4.2 — Remove the 8 dead strings (report_sending STAYS)

All 8 keys below have ZERO `R.string.` usages after T1.12/T2.13/T3.2 (grep-verified).
`report_sending` is USED by T1.12 and must NOT be removed. Run each grep first — any
hit means STOP and report.

Delete from **`app/src/main/res/values/strings.xml`** (whole `<string ...>` line each):
`player_finish`, `player_report`, `admin_reports_status_open`,
`admin_reports_status_resolved`, `admin_reports_status_dismissed`,
`profile_language_subtitle`, `profile_alias_saved`, `login_google_failed`.

Then delete the same-named lines from **`app/src/main/res/values-hi/strings.xml`** if
present (they are — T3.11 added the three admin_reports_status_* ones; the others
existed). If a line is absent there, that is fine.

**Do NOT** touch any other string, any comment block around them, or
`report_sending` / `report_submit` / `history_avg_score` / `home_daily_meta_untimed`.

**Verify:** `./gradlew :app:processDebugResources` (falls back to
`./gradlew :app:assembleDebug` if the task name is missing);
`grep -rn "player_finish\|player_report\"\|admin_reports_status_\|profile_language_subtitle\|profile_alias_saved\|login_google_failed" app/src/main/res`
returns nothing (note: `player_report\"` keeps this from matching `player_report_*`
keys — check none exist first with
`grep -n "player_report" app/src/main/res/values/strings.xml`; if OTHER
`player_report_...` keys exist, only the exact `name="player_report"` line goes).
Commit: `fix(T4.2): remove strings that no code references`.

### T4.3 — Remove two unused imports in AppComponents.kt

`testTag` and `ViewModelProvider` are imported but never used in the file
(grep-verified: the only hits are the import lines themselves).

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/ui/components/AppComponents.kt`**

- ANCHOR (unique):
  ```kotlin
  import androidx.compose.ui.platform.testTag
  import androidx.lifecycle.ViewModelProvider
  ```
- After: (delete both lines — empty)

**Verify:** `./gradlew :app:compileDebugKotlin`. Commit:
`fix(T4.3): drop unused testTag and ViewModelProvider imports`.

### T4.4 — Delete the boilerplate instrumented test and the empty leftover dirs

- `app/src/androidTest/java/me/shutterspeedlabs/prayasnow/ExampleInstrumentedTest.kt`
  is the Android-Studio template (asserts the package name only). Delete the file
  (`git rm`).
- `app/src/main/java/com/example/` (and its `com/` parent) and
  `app/src/main/java/me/shutterspeedlabs/prayasnow/utils/` exist on disk but are EMPTY
  (verified: `find` returns 0 files). Remove with `rmdir` — **STOP if either is NOT
  empty** (something lives there and this task must not delete it).
  Empty dirs are not tracked by git, so this part produces no diff.

**Verify:** `./gradlew :app:compileDebugKotlin` (androidTest sources are not compiled
by this, which is fine — the deleted file was never referenced);
`test -d app/src/main/java/com || echo gone`; `test -d app/src/main/java/me/shutterspeedlabs/prayasnow/utils || echo gone`.
Commit: `fix(T4.4): remove the template instrumented test and empty package dirs`.

### T4.5 — Delete the stale old-package Room schemas

`app/schemas/com.example.prayasnow.data.AppDatabase/` (schemas 1–7) belongs to the
abandoned `com.example` package; the real schemas live in
`app/schemas/me.shutterspeedlabs.prayasnow.data.AppDatabase/` (7.json, 8.json present).

- Run: `git rm -r "app/schemas/com.example.prayasnow.data.AppDatabase"`.

**Do NOT** touch the `me.shutterspeedlabs.prayasnow.data.AppDatabase` directory or any
build file (the schemas dir path is derived from the class package, which is correct
now).

**Verify:** `git status --short` shows only that directory deleted;
`./gradlew :app:assembleDebug` passes (Room's schema location is unchanged). Commit:
`fix(T4.5): delete the stale com.example Room schema directory`.

### T4.6 — Ignore Python caches in .gitignore

No `__pycache__` files are currently tracked or present, but `tools/content/` is a
Python project and running it will litter the tree.

**File: `.gitignore`**

- ANCHOR (unique — the block end):
  ```gitignore
  .qoder/
  firestore-debug.log
  build-check.log
  ```
- After:
  ```gitignore
  .qoder/
  firestore-debug.log
  build-check.log

  # Python tooling caches
  __pycache__/
  *.pyc
  ```

**Verify:** `grep -n "__pycache__" .gitignore` returns 1 line; `git status --short`
shows only .gitignore modified. Commit: `fix(T4.6): ignore python cache files`.

### T4.7 — Bring the docs back in sync with the code

**File 1: `README.md`**

Edit 1 — the project-layout tree shows the abandoned package.

- ANCHOR (unique): `app/src/main/java/com/example/prayasnow/`
- After: `app/src/main/java/me/shutterspeedlabs/prayasnow/`

Edit 2 — the Firebase section calls the real id a placeholder.

- ANCHOR (unique):
  ```markdown
  `app/`. The current id is the development placeholder `com.example.prayasnow`;
  ```
- After:
  ```markdown
  `app/`. The current id is `me.shutterspeedlabs.prayasnow`, registered in the Firebase
  project `prayasnow-app-c8a0b`;
  ```
  (The following sentence pointing at docs/RELEASE.md stays.)

Edit 3 — "Known limitations" bullets (four stale claims).

- ANCHOR (unique):
  ```markdown
  - Single-choice questions only; no image-based questions yet.
  - No leaderboard, analytics, notifications or reminders.
  - English UI; Hindi copy is stored but not surfaced, and the admin panel still keeps its
    labels inline rather than in `strings.xml`.
  ```
- After:
  ```markdown
  - Single-choice questions only.
  - No analytics, notifications or reminders; leaderboards exist per exam (all-time and
    weekly).
  - English and Hindi UI; the in-app language switch (Profile) drives every screen's
    strings.
  ```

Edit 4 — the merge claim.

- ANCHOR (unique):
  ```markdown
  - Two devices editing the same resumable session resolve last-write-wins.
  ```
- After:
  ```markdown
  - Two devices editing the same resumable session merge per question: the later edit of
    each question wins and disjoint answers combine (commutative merge, see
    `SessionMerge.kt`).
  ```

**File 2: `QUIZ_SYSTEM.md`**

Edit 5 — stale schema version.

- ANCHOR (unique): `Room (schema v4, exported to `app/schemas/`) mirrors the profile, the catalogue, sessions,`
- After: `Room (schema v8, exported to `app/schemas/`) mirrors the profile, the catalogue, sessions,`

Edit 6 — the category table omits current affairs.

- ANCHOR (unique):
  ```markdown
  | `category` | string | `SCHOOL` or `COMPETITIVE`; drives the Exams screen grouping and filters |
  ```
- After:
  ```markdown
  | `category` | string | `SCHOOL`, `COMPETITIVE` or `CURRENT_AFFAIRS`; drives the Exams screen grouping and filters |
  ```

**File 3: `docs/RELEASE.md`**

Edit 7 — section 1 describes a rename that already happened.

- ANCHOR (unique):
  ```markdown
  The project currently builds as `com.example.prayasnow`, which Play will not accept. Pick
  the real id (for example `com.shutterspeedlabs.prayasnow`) and change it in this order:

  1. Firebase console → add an Android app with the new package name → download the new
     `google-services.json` → replace `app/google-services.json`.
  2. `app/build.gradle.kts` → `applicationId` **and** `namespace`.
  3. Move `app/src/main/java/com/example/prayasnow/` to the new package path and update the
     `package` declarations plus `app/src/androidTest` and `app/src/test`.
  4. Re-run the instrumented suite (section 6) — the flows hardcode the component name
     `com.example.prayasnow/.MainActivity` in their shell launch and must be updated.
  ```
- After:
  ```markdown
  The app builds as `me.shutterspeedlabs.prayasnow` and the Firebase project
  (`prayasnow-app-c8a0b`) already has an Android app registered for that id. Before the
  first upload, only confirm the pairing is intact:

  1. Firebase console → Project settings → the registered Android app's package name is
     `me.shutterspeedlabs.prayasnow`, and `app/google-services.json` matches it.
  2. `app/build.gradle.kts` → `applicationId` and `namespace` are both
     `me.shutterspeedlabs.prayasnow`.
  3. Re-run the instrumented suite (section 6) against the deployed rules.
  ```

Edit 8 — release blocker 2 is already resolved.

- ANCHOR (unique):
  ```markdown
  2. **The application id is still the `com.example.prayasnow` placeholder** and the
     Firebase app is registered against it. Section 1.
  ```
- After: (delete — empty)

Edit 9 — renumber the remaining blocker.

- ANCHOR (unique): `3. **A public privacy policy URL has to exist.**`
- After: `2. **A public privacy policy URL has to exist.**`

**Do NOT** touch the legacy-paths bullet, the outbox bullet, or the rest of section 1's
heading; do NOT fix RELEASE.md's `FirestoreRulesTest` command line — T1.1 already did.

**Verify:** `grep -rn "com.example" README.md QUIZ_SYSTEM.md docs/RELEASE.md` returns
NOTHING. Commit: `fix(T4.7): align README, QUIZ_SYSTEM and RELEASE docs with the shipped code`.

### T4.8 — settings.gradle.kts: drop the dead plugins block and the duplicate Google mirror

`pluginManagement.plugins` pins AGP **8.2.2** — but the build actually uses 8.9.2 (the
root `build.gradle.kts` declares AGP/Kotlin via the version catalog and Hilt/GMS with
explicit versions). The block is dead and actively misleading. `maven.google.com` is
also redundant in both blocks (`google()` already points there).

**File: `settings.gradle.kts`**

Edit 1 — delete the plugins block (and keep `pluginManagement` valid).

- ANCHOR (unique):
  ```kotlin
        maven { url = uri("https://jitpack.io") }
    }
    
    plugins {
        id("com.android.application") version "8.2.2"
        id("org.jetbrains.kotlin.android") version "1.9.24"
        id("com.google.dagger.hilt.android") version "2.51.1"
        id("com.google.gms.google-services") version "4.4.1"
    }
  ```
- After:
  ```kotlin
        maven { url = uri("https://jitpack.io") }
    }
  ```

Edit 2 — remove BOTH duplicate mirror lines (identical text, use replaceAll).

- ANCHOR (2 occurrences):
  ```kotlin
        maven { url = uri("https://maven.google.com") }
  ```
- replaceAll → delete (empty). (`google()` stays in both blocks; **jitpack stays**.)

**Do NOT** touch `rootProject.name`, `include`, `repositoriesMode`, `google()`,
`mavenCentral()`, or jitpack. If the build fails after this, STOP, revert with
`git checkout -- settings.gradle.kts`, log `STOPPED (plugin resolution regressed)`, and
continue with T4.9.

**Verify:** `./gradlew :app:assembleDebug` passes (this exercises both plugin and
dependency resolution); `grep -n "maven.google.com\|8.2.2" settings.gradle.kts` returns
nothing. Commit: `fix(T4.8): drop the stale pluginManagement plugins block and duplicate Google mirror`.

### T4.9 — build_current_affairs.py: no machine-specific paths, no dead duplicate

**Bugs:** `BASE` hardcodes an ephemeral session directory under `/home/kisna/...` (the
monthly `webfetch_call_*.txt` captures live there, nowhere in the repo), and
`_find_date_legacy` is an unreferenced duplicate of `find_date`.

**File: `tools/content/build_current_affairs.py`**

Edit 1 — BASE from the script's own location, env-overridable.

- ANCHOR (unique):
  ```python
  BASE = ("/home/kisna/.qoder/tmp/-run-media-kisna-AutoData-codes-AndroidProjects-PrayasNow/"
          "tool-outputs/session-3dfe7930-ea67-4066-81d4-7c48809f2133")
  ```
- After:
  ```python
  # Source files (the SATHEE webfetch_call_*.txt captures) must be placed in BASE.
  # Defaults to this script's directory; override with PRAYASNOW_CA_BASE.
  BASE = os.environ.get("PRAYASNOW_CA_BASE", os.path.dirname(os.path.abspath(__file__)))
  ```

Edit 2 — delete the dead duplicate (it is never called; `find_date` at line ~73 is the
real one).

- ANCHOR (unique):
  ```python
  def _find_date_legacy(text):
      for rx, kind in DATE_PATTERNS:
          m = rx.search(text)
          if not m:
              continue
          if kind == 3:
              month, day, year = m.group(1), int(m.group(2)), m.group(3)
          else:
              day, month, year = int(m.group(1)), m.group(2), m.group(3)
          mm = MONTH_ABBR[month[:3].lower()]
          return f"{year}-{mm:02d}-{day:02d}"
      return None


  ```
- After: (delete — empty)

**Verify:** `python3 -m py_compile tools/content/build_current_affairs.py`;
`grep -n "_find_date_legacy\|kisna" tools/content/build_current_affairs.py` returns
nothing. Commit: `fix(T4.9): make the current-affairs builder path-independent and drop its dead duplicate`.

### T4.10 — Version-catalog audit (FLAGGED — skip unless the user approves)

**Status:** SKIP by default (log `SKIPPED (FLAGGED)`). It edits
`gradle/libs.versions.toml` — on the do-not-touch list — to remove unused catalog
entries. T4.8 already removed the misleading `pluginManagement.plugins` versions, which
was the actionable part. Only execute with explicit user approval, and then ONLY after
listing the unused entries and getting sign-off on each.

---

## P5 — Performance

### T5.1 — Room v9: add the indices the hot queries were missing

Every per-user query filters/sorts on combinations Room has no index for (`attempts` by
uid+submittedAtMs, `sessions` by uid+state+updatedAtMs, the outbox drain by
uid+createdAtMs, the catalogue lists by examId+isActive+isPublished+sortOrder,
questions by testId+isActive+orderIndex). Small in tests, but these tables grow with
usage forever.

**Naming rule (CRITICAL):** Room's default index name for `@Index("a","b")` on table
`t` is `index_t_a_b`. The migration below MUST create indices under exactly those
names, or Room's schema validation fails on the next open. Do not "improve" the names.

**File 1: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/AppDatabase.kt`**

Edit 1 — bump the version.

- ANCHOR (unique): `    version = 8,`
- After: `    version = 9,`

Edit 2 — the migration (after `MIGRATION_6_7`, which T2.11 left in place; its
`imageUrl` line makes the anchor unique).

- ANCHOR (unique):
  ```kotlin
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "imageUrl", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
            }
        }
  ```
- After:
  ```kotlin
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "imageUrl", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Version 9 adds the indices the hot queries were missing (mirrored by the @Index
         * annotations in OfflineCache.kt). Names follow Room's own default
         * `index_<table>_<cols>` convention so schema validation passes. The migration
         * only covers databases upgrading 8 → 9; devices at ≤ 7 take the destructive
         * reset and get the indices from the entity schema.
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_attempts_uid_submittedAtMs " +
                        "ON attempts(uid, submittedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_attempts_uid_testId_submittedAtMs " +
                        "ON attempts(uid, testId, submittedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sessions_uid_state_updatedAtMs " +
                        "ON sessions(uid, state, updatedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_outbox_uid_createdAtMs " +
                        "ON outbox(uid, createdAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cached_tests_examId_isActive_isPublished_sortOrder " +
                        "ON cached_tests(examId, isActive, isPublished, sortOrder)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cached_questions_testId_isActive_orderIndex " +
                        "ON cached_questions(testId, isActive, orderIndex)"
                )
            }
        }
  ```

Edit 3 — registration. **STOP rule:** if this anchor contains `MIGRATION_7_8`,
T2.11 has not been done — STOP, do T2.11 first.

- ANCHOR (unique):
  ```kotlin
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
  ```
- After:
  ```kotlin
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_8_9)
  ```

**File 2: `app/src/main/java/me/shutterspeedlabs/prayasnow/data/OfflineCache.kt`** —
the matching annotations (five small edits):

1. `CachedAttempt`:
   - ANCHOR: `@Entity(tableName = "attempts", indices = [Index("uid"), Index("uid", "testId")])`
   - After:
     ```kotlin
     @Entity(
         tableName = "attempts",
         indices = [
             Index("uid"),
             Index("uid", "testId"),
             Index("uid", "submittedAtMs"),
             Index("uid", "testId", "submittedAtMs")
         ]
     )
     ```
2. `CachedSession`:
   - ANCHOR: `@Entity(tableName = "sessions", primaryKeys = ["uid", "testId"], indices = [Index("uid")])`
   - After:
     ```kotlin
     @Entity(
         tableName = "sessions",
         primaryKeys = ["uid", "testId"],
         indices = [Index("uid"), Index("uid", "state", "updatedAtMs")]
     )
     ```
3. `OutboxEntry`:
   - ANCHOR: `@Entity(tableName = "outbox", indices = [Index("uid")])`
   - After:
     ```kotlin
     @Entity(tableName = "outbox", indices = [Index("uid"), Index("uid", "createdAtMs")])
     ```
4. `CachedTest`:
   - ANCHOR: `@Entity(tableName = "cached_tests", indices = [Index("examId")])`
   - After:
     ```kotlin
     @Entity(
         tableName = "cached_tests",
         indices = [Index("examId"), Index("examId", "isActive", "isPublished", "sortOrder")]
     )
     ```
5. `CachedQuestion`:
   - ANCHOR: `@Entity(tableName = "cached_questions", indices = [Index("testId"), Index("examId")])`
   - After:
     ```kotlin
     @Entity(
         tableName = "cached_questions",
         indices = [Index("testId"), Index("examId"), Index("testId", "isActive", "orderIndex")]
     )
     ```

**Do NOT** touch `User`, `CachedExam`, `CachedBookmark`, any DAO query, or
`.fallbackToDestructiveMigration()`.

**Verify:** `./gradlew :app:assembleDebug` (kapt regenerates and Room exports the
schema); `git status --short` must show `9.json` ADDED under
`app/schemas/me.shutterspeedlabs.prayasnow.data.AppDatabase/` and BOTH files modified —
nothing else. Read `9.json` and confirm it contains
`"index_attempts_uid_submittedAtMs"` etc. **STOP rule:** if kapt fails with a Room
index-name mismatch error, STOP, `git checkout` both files, delete `9.json`, log
`STOPPED (Room index mismatch)`. Commit:
`fix(T5.1): add missing Room indices (schema v9)`.

### T5.2 — OutboxSync: build every entry through the shared put() helper

`enqueueSessionReset` and `enqueueBookmarkRemove` hand-build `OutboxEntry`
(duplicating the `$KIND|$uid|$docId` id and `nextTimestamp` logic) while the other
three enqueues use the private `put(uid, kind, docId, payload)` helper. Same behavior,
one code path.

**File: `app/src/main/java/me/shutterspeedlabs/prayasnow/sync/OutboxSync.kt`**

Edit 1 — `enqueueSessionReset`.

- ANCHOR (unique):
  ```kotlin
    suspend fun enqueueSessionReset(uid: String, testId: String) {
        database.outboxDao().put(
            OutboxEntry(
                id = "${OutboxKind.SESSION_RESET.name}|$uid|$testId",
                uid = uid,
                kind = OutboxKind.SESSION_RESET.name,
                docId = testId,
                payloadJson = "",
                createdAtMs = nextTimestamp(uid)
            )
        )
    }
  ```
- After:
  ```kotlin
    suspend fun enqueueSessionReset(uid: String, testId: String) = put(
        uid = uid,
        kind = OutboxKind.SESSION_RESET,
        docId = testId,
        payload = ""
    )
  ```

Edit 2 — `enqueueBookmarkRemove`.

- ANCHOR (unique):
  ```kotlin
    suspend fun enqueueBookmarkRemove(uid: String, questionId: String) {
        database.outboxDao().put(
            OutboxEntry(
                id = "${OutboxKind.BOOKMARK_REMOVE.name}|$uid|$questionId",
                uid = uid,
                kind = OutboxKind.BOOKMARK_REMOVE.name,
                docId = questionId,
                payloadJson = "",
                createdAtMs = nextTimestamp(uid)
            )
        )
    }
  ```
- After:
  ```kotlin
    suspend fun enqueueBookmarkRemove(uid: String, questionId: String) = put(
        uid = uid,
        kind = OutboxKind.BOOKMARK_REMOVE,
        docId = questionId,
        payload = ""
    )
  ```

**STOP rule:** if the private helper is not
`private suspend fun put(uid: String, kind: OutboxKind, docId: String, payload: String)`
(verified at OutboxSync.kt ~line 193), STOP and report instead of adapting the calls.

**Do NOT** touch `enqueueSession`, `enqueueAttempt`, `enqueueBookmarkAdd`, `put`,
`nextTimestamp`, or the `apply`/`flush` logic.

**Verify:** `./gradlew :app:testDebugUnitTest` (OutboxOrderingTest exercises the
ordering) and `grep -n "OutboxEntry(" app/src/main/java/me/shutterspeedlabs/prayasnow/sync/OutboxSync.kt`
returns only the `put` helper's construction. Commit:
`fix(T5.2): build session-reset and bookmark-remove outbox entries through the shared helper`.

### T5.3 and T5.4 — remaining performance findings (FLAGGED — skip unless the user approves)

**Status:** SKIP both by default (log `SKIPPED (FLAGGED)`). These two findings need
on-device measurement (Android Studio profiler / macrobenchmark) before and after a fix
— a smaller executor cannot validate them, and guessing an "optimization" without
numbers is how regressions get shipped.

If the user approves one of them: STOP first and ask for the original finding text and
the screen it names. Do not implement from memory.

---

## P6 — Tests

### T6.1 — Unit tests for the merge, the fail-soft decoders, the pack parser, and zero-max grading

Four additions to `app/src/test/java/me/shutterspeedlabs/prayasnow/`. All types are in
the same module, so `internal` visibility (`mergeSessions`, `OfflineJson`) is
accessible from these tests.

**File 1 (new): `app/src/test/java/me/shutterspeedlabs/prayasnow/data/SessionMergeTest.kt`**

```kotlin
package me.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test as JUnitTest

class SessionMergeTest {

    private fun session(
        updatedAtMs: Long,
        vararg responses: QuestionResponse
    ) = TestSession(
        testId = "t1",
        examId = "e1",
        mode = TestMode.EXAM,
        responses = responses.associateBy { it.questionId },
        startedAtMs = 0L,
        updatedAtMs = updatedAtMs
    )

    private fun response(questionId: String, selected: Int, stamp: Long) = QuestionResponse(
        questionId = questionId,
        selectedIndex = selected,
        updatedAtMs = stamp
    )

    @JUnitTest
    fun `the later edit of a shared question wins`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q1", 3, 200))
        assertEquals(3, mergeSessions(a, b).responses["q1"]?.selectedIndex)
    }

    @JUnitTest
    fun `answers to different questions union`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q2", 2, 200))
        val merged = mergeSessions(a, b)
        assertEquals(1, merged.responses["q1"]?.selectedIndex)
        assertEquals(2, merged.responses["q2"]?.selectedIndex)
    }

    @JUnitTest
    fun `merging is commutative on responses`() {
        val a = session(100, response("q1", 1, 100), response("q3", 0, 90))
        val b = session(200, response("q1", 2, 150), response("q2", 3, 200))
        assertEquals(
            mergeSessions(a, b).responses,
            mergeSessions(b, a).responses
        )
    }

    @JUnitTest
    fun `merging with the same snapshot again changes nothing`() {
        val a = session(100, response("q1", 1, 100))
        val b = session(200, response("q1", 2, 200))
        val once = mergeSessions(a, b)
        val twice = mergeSessions(once, b)
        assertEquals(once, twice)
    }

    @JUnitTest
    fun `a submission from either side ends the run`() {
        val a = session(100, response("q1", 1, 100))
        val submitted = session(200, response("q1", 2, 200))
            .copy(state = SessionState.SUBMITTED)
        assertEquals(SessionState.SUBMITTED, mergeSessions(a, submitted).state)
        assertEquals(SessionState.SUBMITTED, mergeSessions(submitted, a).state)
    }
}
```

**File 2 (new): `app/src/test/java/me/shutterspeedlabs/prayasnow/data/OfflineJsonDecodeTest.kt`**

```kotlin
package me.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test as JUnitTest

class OfflineJsonDecodeTest {

    @JUnitTest
    fun `a blank or corrupt session payload decodes to null`() {
        assertNull(OfflineJson.decodeSession(""))
        assertNull(OfflineJson.decodeSession("null"))
        assertNull(OfflineJson.decodeSession("not json at all"))
    }

    @JUnitTest
    fun `a valid session payload round-trips`() {
        val session = TestSession(
            testId = "t1",
            examId = "e1",
            mode = TestMode.EXAM,
            responses = mapOf("q1" to QuestionResponse("q1", 1, updatedAtMs = 5L)),
            startedAtMs = 1L,
            updatedAtMs = 2L,
            remainingSeconds = 60
        )
        assertEquals(session, OfflineJson.decodeSession(OfflineJson.encodeSession(session)))
    }

    @JUnitTest
    fun `corrupt section and string lists decode to empty`() {
        assertEquals(emptyList<TestSection>(), OfflineJson.decodeSections("nope"))
        assertEquals(emptyList<String>(), OfflineJson.decodeStrings("[1,"))
    }
}
```

**STOP rule:** if `decodeSession(...)` does not compile against a nullable return, or
`encodeSession` does not exist, T1.11 was not executed — STOP and do T1.11 first.

**File 3 (new): `app/src/test/java/me/shutterspeedlabs/prayasnow/data/ContentPackRoundTripTest.kt`**

Copy the minimal valid pack JSON that the existing
`app/src/test/java/me/shutterspeedlabs/prayasnow/data/ContentPackTest.kt` builds
(reuse its fixture exactly so the pack passes validation), then add to its question
object: `"latexFormula": "\\frac{a}{b}", "formulaDisplay": "a/b",
"imageUrl": "https://example.com/x.png"`. Parse it with `parseContentPack(json)` and
assert: `result.errors` is empty, and the parsed `Question` carries
`latexFormula == "\\frac{a}{b}"`, `formulaDisplay == "a/b"`,
`imageUrl == "https://example.com/x.png"`.

**STOP rule:** if the fixture in ContentPackTest is not a complete valid pack, base the
test on `app/src/main/assets/sample_content_school.json`'s first exam/test/question
instead — do not invent a pack shape.

**File 4 (addition): `app/src/test/java/me/shutterspeedlabs/prayasnow/data/AttemptGradingTest.kt`**

- ANCHOR (unique — the end of the practice-mode test):
  ```kotlin
        assertEquals(0, graded.scoreHundredths)
        assertEquals(200, graded.maxScoreHundredths)
        assertEquals(0, graded.accuracyPercent)
    }
  ```
- After:
  ```kotlin
        assertEquals(0, graded.scoreHundredths)
        assertEquals(200, graded.maxScoreHundredths)
        assertEquals(0, graded.accuracyPercent)
    }

    @JUnitTest
    fun `an empty run grades to zero without dividing by zero`() {
        val graded = gradeAttempt(test, emptyList(), emptyMap(), TestMode.EXAM)
        assertEquals(0, graded.scoreHundredths)
        assertEquals(0, graded.maxScoreHundredths)

        val attempt = createAttempt(
            test = test,
            examName = "Exam",
            questions = emptyList(),
            responses = emptyMap(),
            mode = TestMode.EXAM,
            startedAtMs = 0L,
            submittedAtMs = 0L
        )
        assertEquals(0, attempt.percent)
    }
  ```

**Verify:** `./gradlew :app:testDebugUnitTest` — all tests pass, including the new
ones. Commit: `fix(T6.1): unit-test the session merge, offline decoding, pack parser and zero-max grading`.

### T6.2 — Rules suite green after T1.13 (only if T1.13 was executed)

If T1.13 ran, run the emulator-based rules suite from `tools/rules-test/` (use the
command its README/package.json defines — never invent one) and confirm every case
passes, including the retraction cases T1.13 added. If T1.13 was skipped, log
`SKIPPED (T1.13 not executed)` and commit nothing.

**Verify:** the suite's own output. Commit (only when executed):
`fix(T6.2): keep the rules suite green after the report-retraction change`.

### T6.3 — Connected instrumentation run (FLAGGED — skip unless the user approves)

**Status:** SKIP by default (log `SKIPPED (FLAGGED)`). The E2E flows
(`LoginFlowTest`, `PracticeFlowTest`, `ExamModeFlowTest`, `AccountLifecycleTest`,
`FirestoreRulesTest`) need a device or emulator and deployed Firestore rules. Never
launch an emulator (§A.2). If the user provides a connected device AND approves, run:

```bash
./gradlew :app:connectedDebugAndroidTest
```

**STOP rule:** if the run fails for environment reasons (no device, rules not
deployed), STOP and report — do not try to fix tests by weakening assertions.

---

## Closing checklist (executor: do this once, after the last executed task)

1. `./gradlew :app:assembleDebug :app:testDebugUnitTest` — must pass.
2. `docs/review-fix-log.md` — every task in this plan has a row (DONE / SKIPPED (FLAGGED)
   / STOPPED), every DONE row has a commit hash.
3. `git log --oneline` — one commit per DONE task, all in `fix(<task-id>): ...` form,
   in plan order.
4. `git status` — clean (except `docs/review-fix-log.md` if you append a final summary
   row; commit that too: `fix(log): final review-fix run summary`).
5. Report to the user which tasks were SKIPPED (FLAGGED) — by default that list is:
   **T1.13** (firestore.rules + functions + deploy), **T2.15** (catalogue-sync gating,
   design decision), **T4.10** (version-catalog audit), **T5.3/T5.4** (need on-device
   profiling), **T6.3** (needs a device) — plus anything that hit a STOP rule.
6. Do NOT delete this plan document. It is the record of what was designed.

---

*Plan ends. Facts verified against the tree on 2026-11-14; anchors are exact as of that
date. If a task's ANCHOR no longer matches because an earlier task changed that file,
the earlier task's "After" code is the expected state.*
