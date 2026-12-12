# RummyScore UI and gameplay implementation report

Prepared on 2026-12-10 for 1.2.0-preview.2, versionCode 4.

For the newer computer-strategy and larger-card update, see
[computer-play-fix.md](computer-play-fix.md). The artifact below records the
earlier preview.2 verification.

## Implemented behavior

- Separated card groups show their classification, card values and penalty
  contribution. Group validity comes from the existing rules. The hand estimate
  uses the existing grouping/scoring algorithm and applies the 80-point cap.
  Per-group contributions precede that cap.
- Multi-selection, reassignment, group removal, long-press dragging and left/right
  movement work with physical card IDs. Sorting and suggested groups remain
  available. Group boundaries, selected-card lift and clear labels support touch
  play. Card size adapts to the available height, and controls and groups scroll
  on narrow landscape displays. Game tables use full-screen landscape, with
  system bars available by edge swipe and restored when leaving the table.
- Results remain over the playing table. The modal shows a generated trophy
  header, live initials, winner, points, player and round counts, rankings and
  completion status. It includes Play Again, point table, details, dashboard and
  close actions. Scorekeeper details show actual saved round scores. Practice and
  online details show final hands when the hand has ended.
- Scorekeeper pool games complete automatically when exactly one eligible player
  remains. The final round and completion flag commit in one Room transaction.
  Existing eligible leaders and ties are calculated by the scoring engine.
  Points games still finish through explicit owner confirmation.
- The manual point table pins players and totals while round columns render in a
  lazy horizontal list. Names, initials, leaders, winners and elimination rounds
  accompany the live accumulated scores.
- Showing a scorekeeper result records an acknowledgement of that game result.
  Reopening and correcting a game allows a new final result. Practice and online
  result views also retain dismissal acknowledgements. Results can be reopened
  manually without crediting coins again.
- Practice stays at the table after a hand ends. Play Again uses the same persisted
  wallet and grants the existing free refill when the balance is empty. The
  existing settlement path remains responsible for coin changes.
- Builds without an embedded service origin now allow an explicitly confirmed
  trusted HTTPS origin. The connection checks server protocol compatibility.
  A configured production origin remains fixed for that build.
- Room invitations contain the service origin and code and can open the Android
  app through a validated native link. The user confirms the service before a
  session is created. Room codes can also be copied or entered manually.
- Hosts can configure a two-to-six-player lobby limit. The server enforces the
  limit and host permissions. It controls turns, readiness, scores, final hand
  publication and rematches. Final hands are published only after completion
  to approved participants. Starting another hand removes their publication.
- Guests can leave a lobby after confirmation; hosts can close their room after
  confirmation. Reopening the same invitation triggers navigation again.

## Files and components

New application components include `GameResultsDialog.kt`, `GroupAssessment.kt`,
`GroupedHandRow.kt` and `RoomInvitation.kt`.

Updated components include `ImmersiveRummyTable.kt`, `OnlineScreen.kt`,
`OnlineViewModel.kt`, `OnlineClient.kt`, `HandGuidance.kt`,
`PracticeScreen.kt`, `PracticeModel.kt`, `GameScreen.kt`,
`RummyScoreTable.kt`, `RummyScoreApp.kt`, `MainActivity.kt`,
`ImmersiveGameWindow.kt`, `AndroidManifest.xml` and `app/build.gradle.kts`.

Scoring and persistence changes are in `domain/.../Game.kt` and
`data/.../RoomGameRepository.kt`. Backend changes are in `server/src/store.mjs`.
New tests cover winner detection, group assessment, invitations, atomic pool
completion, popup recovery, declarations, gestures and lobby configuration.

The trophy asset and its complete built-in imagegen prompt are documented in
[winner-trophy-art.md](../assets/winner-trophy-art.md). Player names and results
are rendered by Compose. The supplied video could not be accessed, so the
screenshots and existing game rules guided implementation.

## Data and rules

The Android Room schema and SQLite server schema remain compatible with current
saved databases. Completion uses the existing completed field. Popup
acknowledgements use private application preferences. Optional server JSON fields
default to the previous six-seat limit and first hand for legacy records.

The existing 13-card Points and Classic Rummy scoring rules apply independently.
Offline cumulative scorekeeper rankings use the lowest eligible accumulated
score. An ongoing leader becomes a final winner only after valid completion.
Equal lowest scores produce a tie. A valid 13-card declaration determines that
hand's winner independently of scorekeeper totals.

The current scorekeeper formats have no configured fixed-round mode. Completion
uses their existing pool thresholds or explicit Finish Game action.

## Deployment and APK generation

Build and test locally with JDK 21 and Android SDK 35.

```powershell
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:assembleBenchmark :app:assembleBenchmarkAndroidTest
node --test server/test/*.test.mjs
```

The preview uses package `com.rummyscore.app.benchmark` and the name
RummyScore Preview. It installs alongside the older scorekeeper release.
For an owner-signed update to `com.rummyscore.app`, configure the existing
release key privately and build with

```powershell
.\gradlew.bat :app:assembleRelease -PrequireReleaseSigning=true -PrummyServerUrl=https://YOUR-DOMAIN
```

Validate a signed update with `scripts/verify-release.ps1` and a copy of the
previous signed APK. Preserve the owner signing identity for updates.

Live multiplayer requires a deployed persistent Node service, an HTTPS domain
and the updated server code. Follow [online-deployment.md](online-deployment.md)
for systemd, Caddy, backups and the exact environment values. The APK can either
embed that origin or accept its explicit entry in Play with friends.

## Verification

- Latest Preview APK and matching instrumentation APK compiled successfully.
  `:app:lintBenchmark` passed: zero errors, ten warnings. Remaining warnings
  concern dependency/catalog maintenance, one ClassicTable collection-state
  declaration, resource qualifiers and an unused image; they are not a claim of
  a warning-free release.
- App JVM: 21 passed. Domain JVM: 20 passed. Server: 64 passed, including
  two-to-six-player scenarios, privacy, replay protection and rematches.
- Database instrumentation: seven passed, including atomic pool completion and
  reopening/correcting saved rounds.
- Full Android regression: 29 passed. The final targeted run passed six tests
  covering repeated invitations, host limits/readiness/close confirmation,
  guest-leave confirmation, legacy pool auto-completion, popup recreation,
  practice declarations and single coin settlement. These overlap the full run;
  together they cover 31 distinct application tests.
- Separate force-stop preparation and restoration checks each passed.
- Smaller-screen regression: nine passed at 1080x2400, density 440 and font
  scale 1.3, including card-to-footer bounds checks. Original emulator size,
  density and font scale were restored afterward.
- The emulator displayed an Android **System UI isn't responding** dialog during
  screenshot collection. This is a system-process warning, not a RummyScore
  crash; it was cleared before recapturing. Passing Compose tests do not measure
  physical-phone frame timing or prove the absence of OS-level stalls.
- The normal-display winner scenarios passed again (three tests) after clearing
  the system warning. Actual emulator captures are saved in
  [winner-popup-mobile.png](screenshots/winner-popup-mobile.png) and
  [grouped-table-mobile.png](screenshots/grouped-table-mobile.png).
- Evidence logs are retained locally under `.tools/dec10-*.log`. Tests use an
  isolated emulator package and seeded fixtures; they are not public-server or
  physical-phone results.

### Installable local artifact

`app/release/RummyScore-1.2.0-preview.2.apk`

- Package: `com.rummyscore.app.benchmark`; label: **RummyScore Preview**.
- Version: **1.2.0-preview.2**, versionCode **4**; Android 8.0 or later.
- Size: **23,627,590 bytes**. ARM64, ARMv7, x86 and x86_64 libraries included.
- APK Signature Scheme v2 verification passed. Certificate matches the earlier
  Preview APK. This is a debug-key-signed, non-debuggable Preview, not an
  owner-signed production release.
- SHA-256: `EE85DAA73A990A7626F8C062C8BBBF2232225B5AE6F4FBD9B74793DEAD7060F5`.

Install this file and open **RummyScore Preview**. It installs separately from
the older owner-signed **RummyScore** app. Export old scorekeeper games from the
older app and import them into Preview when needed. Preserve the older app and
its data until transfer is verified. Existing Preview updates use the same
package and signing identity.

### External checks still pending

The user selected local preparation first because hosting and a phone are not
ready. No public service has been deployed and no owner signing credentials
were configured. The emulator installation succeeded, but physical Redmi
scrolling/frame timing, multiplayer across real phones on different networks,
public HTTPS latency and an owner-signed upgrade preserving existing data still
require those resources. Follow [device-release-checks.md](device-release-checks.md)
and [online-deployment.md](online-deployment.md) when they are ready. Do not
publish this Preview as an owner-signed production release or claim those
external checks have passed.
