# Security, performance and reliability review

Review date 2026-12-03.

## Verified source findings

The app uses Kotlin, Compose, Room and Preferences DataStore with explicit constructor injection. Its database is app-private and backups are disabled. The source manifest requests no permissions. The launcher activity is exported for the launcher and does not parse external input. Sharing is initiated by the user with ACTION_SEND and text/plain. There is no file provider or shared-storage database.

Source searches found no sensitive-data logging, embedded credential patterns, allowMainThreadQueries or destructive migration fallback. This is a scoped source review and does not establish that the packaged APK or its dependency graph is free of vulnerabilities.

Additional database encryption is currently deferred. Stored content consists of game names, player names and scores, with no accounts, payment details or authentication credentials. App-private storage and device encryption address the current ordinary-device threat model. An additional database cipher would require key lifecycle, recovery and migration handling. Revisit that decision if sensitive data or a stronger physical-device threat model is introduced.

## Confirmed improvement areas

- Dashboard and history observe every game's full players, rounds and scores. Introduce lightweight summary queries, separate aggregate counts, and observe a full game only while its detail screen is active.
- History uses a scrolling Column and composes all rows. Use a lazy list with stable identifiers and bounded summary pages.
- Round inserts are transactional and validate eligibility, but do not compare an expected round number. A retried or stale submission can append a duplicate round.
- The ViewModel busy flag prevents simultaneous actions only in that instance. Database-level optimistic concurrency is needed for stale forms and other callers.
- A failed games Flow ends observation after catch. Add explicit retry and safe storage error messages.
- Release code/resource shrinking and release signing configuration are absent.
- Existing round edit/delete workflows are not implemented. Any future edits must replay all later eligibility and reject conflicting later scores atomically.
- Current tests cover eight domain scoring cases. Room transaction, persistence, migration/reopen and UI/state restoration coverage is still needed.
- No raster images exist in the project, so no image resizing is currently applicable. Preserve the existing offline vector assets.

## Tooling and measurement status

Two emulators were listed by adb, emulator-5554 and emulator-5556. No physical device was listed. The working folder is not a Git repository according to git status, so tracked-secret and clean-diff checks cannot be established through Git.

A source edit to introduce an isolated, non-debuggable benchmark variant timed out in the IDE bridge after 300 seconds. A subsequent read confirmed that app/build.gradle.kts was unchanged. Build, APK-size and device-state requests were also pending at the time this report was written. No baseline startup, scrolling, save-latency, memory or APK-size measurements have been established in this review. No before/after performance improvement is claimed.

Prior-session checks reported eight passing scoring tests, a successful debug build and passing Android lint. These are historical results and do not verify changes from this review.

## Next verification requirements

Measure a non-debuggable, locally signed benchmark build installed under an isolated application ID. Record device API level, display configuration, dataset size, build settings, compilation mode, sample count and raw aggregate timings. Compare the same workload before and after changes. Keep sample game data out of the user's installation.

Test complete-round rollback, concurrent/stale submission rejection, player removal boundaries, cascade deletion, file-backed reopen with version-1 schema, rules and pool thresholds, ties and eliminated players. Preserve exported Room schemas and add tested migrations for any schema change. Never use destructive fallback.

Run domain and relevant instrumentation/UI tests, Android lint, debug and shrunk release builds. A distribution-signed release requires owner-provided credentials stored outside source control. Archive exact artifacts and R8 mapping securely. Evaluate Baseline Profiles after reproducible measurements exist.

Check small phones, six-player tables, tablets, rotation, large fonts, keyboard insets, accessibility labels and both themes on the selected emulator. A real-device check remains conditional on device availability.

R8 configuration should use isMinifyEnabled, isShrinkResources and proguard-android-optimize.txt with the project's AGP version. See [Android optimization guidance](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization).
