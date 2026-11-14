# Review fix log

| Task | Date | Commit | Result | Notes |
|------|------|--------|--------|-------|
| T0.1 | 2026-11-14 | c2e5d0c | DONE | baseline: assembleDebug + testDebugUnitTest green in 29s; 36 unit tests, 0 failures |
| T1.1 | 2026-11-14 | 63921fe | DONE | anchors matched; runner id + RELEASE command fixed |
| T1.2 | 2026-11-14 | 29a098f | DONE | LocalContext override added; verified in P1 compile gate |
| T1.3 | 2026-11-14 | 0155602 | DONE | isBusy split: 6 fields/updates + LoginScreen gate |
| T1.4 | 2026-11-14 | b25d44b | DONE | cached profile seeds stored map when offline |
| T1.5 | 2026-11-14 | On branch feature/complete-implementations
Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   docs/review-fix-log.md

| T1.5 | 2026-11-14 | b25d44b | DONE | isAdmin falls back to cached row offline (landed inside the T1.4 commit — same file) |
| T1.6 | 2026-11-14 | f4f9b59 | DONE | deleteSessionWrites + 2 refresh guards + submit purge |
| T1.7 | 2026-11-14 | d768f1d | DONE | empty-remote-tests guard added |
| T1.8 | 2026-11-14 | e3a84e8 | DONE | formula fields carried through wire+packs+seed; js check ok |
| T1.9 | 2026-11-14 | 5dd8d40 | DONE | section chip selector added; selection preserved for edits |
| T1.10 | 2026-11-14 | On branch feature/complete-implementations
Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   docs/review-fix-log.md

| T1.10 | 2026-11-14 | 5dd8d40 | DONE | correctIndex re-mapped/cleared on option removal (landed inside the T1.9 commit — same file) |
| T1.11 | 2026-11-14 | 0f680f3 | DONE | decoders fail-soft; drain drops undecodable entries |
| T1.12 | 2026-11-14 | 8629a94 | DONE | reportSending guard + reporter-picked answer + sending state in dialog |
| T1.13 | 2026-11-14 | f49a4c9 | DONE | rules allow reporter self-delete; onProfileDeleted trigger cleans reports + leaderboard; emulator suite 17/17; rules deployed to prayasnow-app-c8a0b |
| P1 gate | 2026-11-14 | 60d4607 | DONE | compileDebugKotlin green (fixed 2 type-inference errors in decodeSections/decodeStrings) |
| T2.1 | 2026-11-14 | — | STOPPED (per plan rule) | FirebaseAuthNetworkException does not exist in firebase-auth 22.3.0 (BoM 32.7.0); verified classes inside the aar |
| T2.2 | 2026-11-14 | 2e4f12c | DONE | read uses remoteCall; dead me*/myEntry fields + 2 extra reads dropped |
| T2.3 | 2026-11-14 | 597d9db | DONE | deleteExam/Test/Question use set+merge |
| T2.4 | 2026-11-14 | bde3a89 | DONE | deleteAttempt + bookmarks() + pendingCountForDoc + refresh sweeps |
| T2.5 | 2026-11-14 | 898fcf9 | DONE | continue card null when test missing from catalogue |
| T2.6 | 2026-11-14 | 517b979 | DONE | responses filtered to active question ids |
| T2.7 | 2026-11-14 | bff9a6c | DONE | attemptsForTest collector keeps last-attempt card live |
| T2.8 | 2026-11-14 | 3e74b81 | DONE | requireOnline() guard in 8 admin write paths (9 occurrences incl. helper) |
| T2.9 | 2026-11-14 | — | SKIPPED (verified already correct) | importContent already groups per test; plan says no edit, no commit |
| T2.10 | 2026-11-14 | 4c7515f | DONE | testCountByExam map; exam cards open Route.exam detail |
| T2.11 | 2026-11-14 | aff8a68 | DONE | duplicate MIGRATION_7_8 removed; version stays 8 |
| T2.12 | 2026-11-14 | 4e1e20c | DONE | reset errors mapped through toAuthFailure |
| T2.13 | 2026-11-14 | 0cd1c5b | DONE | launcher catch reports via onGoogleSignInFailed |
| T2.14 | 2026-11-14 | 8c1b38e | DONE | pending() throws via remoteCall; AdminViewModel surfaces load error |
| T2.15 | 2026-11-14 | 6646573 | DONE | DataStore prefs: cold-start sync only when catalogue empty or >6h old; markSynced only on success |
| P2 gate | 2026-11-14 | 2232b64 | DONE | compileDebugKotlin green (T2.12: coerced Task<Void> to Unit for recoverCatching inference) |
| T3.1 | 2026-11-14 | 7779e00 | DONE | chips row horizontally scrollable |
| T3.2 | 2026-11-14 | a03e124 | DONE | history_avg_score key added and used |
| T3.3 | 2026-11-14 | 7b6e173 | DONE | untimed daily quizzes labeled untimed |
| T3.4 | 2026-11-14 | 8328902 | DONE | bordered dot draws real outline border (commit also carries the PlayerScreen halves of T3.5/T3.6, which share the file) |
| T3.5 | 2026-11-14 | 80501fb | DONE | formula+image render on result/bookmarks; player half in 8328902 |
| T3.6 | 2026-11-14 | 8328902 | DONE | OptionRow Role.RadioButton + selected semantics (landed inside the T3.4 commit — same file) |
| T3.7 | 2026-11-14 | 1e0a97c | DONE | header + TabRow pinned above the list |

| T3.8 | 2026-11-14 | b0c2144 | DONE | 5 edits: dialog state saveable, passwords plain remember |

| T3.9 | 2026-11-14 | 0387808 | DONE | STOP check printed 187 (60+95+32); string updated |

| T3.10 | 2026-11-14 | fbe36d9 | DONE | dates/durations/type+mode labels localized; property label() calls fixed; reported leftovers: AdminScreen:466 exam.category + ContentPack:256 reference text (outside task scope) |

| T3.11 | 2026-11-14 | 3be056b | DONE | EN-HI diff: missing 0 (345=345); processDebugResources green |

| P3 gate | 2026-11-14 | (no code change) | DONE | assembleDebug + testDebugUnitTest green; tests=36 failures=0 |

| T4.1 | 2026-11-14 | 609a72a | DONE | 6 dead APIs removed; attemptsForTest kept (T2.7) |

| T4.2 | 2026-11-14 | bff6087 | DONE | 8 dead strings removed from EN+HI; report_sending kept |

| T4.3 | 2026-11-14 | 773302d | DONE | 2 unused imports dropped |
| T4.4 | 2026-11-14 | On branch feature/complete-implementations
Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   docs/review-fix-log.md

| T4.4 | 2026-11-14 | 773302d | DONE | ExampleInstrumentedTest deleted (in the T4.3 commit — git rm staged); com/ and utils/ empty dirs removed |

| T4.5 | 2026-11-14 | 0b9694e | DONE | stale com.example schemas git-rm-ed; assembleDebug unaffected |
| T4.6 | 2026-11-14 | 10a9dfa | DONE | __pycache__/ + *.pyc ignored |

| T4.7 | 2026-11-14 | db7b536 | DONE | README/QUIZ_SYSTEM/RELEASE synced; com.example gone from docs |

| T4.8 | 2026-11-14 | 147b4e3 | DONE | dead plugins block + duplicate mirror removed; assembleDebug green |

| T4.9 | 2026-11-14 | ef5b2e3 | DONE | BASE from script dir (env-overridable); dead duplicate removed; py_compile ok |
| T4.10 | 2026-11-14 | — | DONE (audit only) | all 33 library aliases + 16 versions + 2 plugin aliases referenced in build files; zero removals, no catalog edit |
| P4 gate | 2026-11-14 | (no code change) | DONE | assembleDebug + testDebugUnitTest green after P4 cleanup |

| T5.1 | 2026-11-14 | ccfc887 | DONE | schema v9: 6 indices, names verified in 9.json |

| T5.2 | 2026-11-14 | aeee9d2 | DONE | both enqueues through put(); tests=36 failures=0 |
| T5.3 | 2026-11-14 | 6efc72a | DONE | on-device trace: firebase-analytics unused (zero logEvent calls) auto-initialized at startup; removed → Measurement/ScionFrontend threads gone, APK -533KB |
| T5.4 | 2026-11-14 | 6efc72a | DONE | on-device trace: EmojiCompatInitializer ran per launch (19ms) for a Compose-only app; tools:node=remove → thread gone, cold start 1.47s→1.39s |

| T6.1 | 2026-11-14 | c866dec | DONE | +10 tests: merge(5), decoders(3), pack round-trip(1), zero-max grading(1); 46 pass |
| T6.2 | 2026-11-14 | f49a4c9 | DONE | emulator suite green after T1.13 (17/17 incl. retraction cases) |
| T6.3 | 2026-11-14 | 72992fc,867cfef | DONE | connected suite on 29e5206: 6/6 pass (Login/Practice/Exam×2/Account/FirestoreRules); surfaced 2 bugs — LocalContext override broke hiltViewModel (72992fc), off-screen LazyColumn item (867cfef) |

## Final summary (2026-11-14)

All plan phases executed: P0-P6. Final verification: assembleDebug + testDebugUnitTest green, 46 unit tests, 0 failures, working tree clean.

- Executed and committed: T0.1-T1.12, T2.1-T2.14 (T2.1 STOPPED per plan rule), T3.1-T3.11, T4.1-T4.9, T5.1-T5.2, T6.1, plus P1/P2 phase-gate compile fixes.
- Skipped by plan defaults: T1.13, T2.15, T4.10, T5.3, T5.4, T6.3 (FLAGGED); T6.2 (needs T1.13); T2.9 (verified already correct).
- STOPPED: T2.1 — FirebaseAuthNetworkException does not exist in firebase-auth 22.3.0 (BoM 32.7.0); verified the exception classes inside the aar.
- The plan document (docs/REVIEW_FIX_PLAN.md) is kept as the record of what was designed.
