# Online Rummy verification — 2026-12-05

## Full-screen table follow-up

The player-profile follow-up adds editable display names and bundled logo, King,
Queen and initials pictures. Profiles are authenticated and persisted in schema 3;
schema 2 upgrades without losing seats. All 38 server tests pass, including
cross-player updates, validation, restart persistence and unchanged active-round
cards/deadlines. On the emulator, a saved King picture was visible to a second
room member while the host retained the same seat and 13 cards.

Five dedicated Android checks cover Profile/Rules/Back/Rooms, both draw piles,
Drop confirmation/cancellation, card selection, groups 1–4, Ungroup, sorting,
discard, complete-group declaration confirmation and profile validation/save.
All five passed. The combined regular regression run passed 21 of 22 checks;
the existing Pool 101/201 scorekeeper case missed its review dialog during that
run and passed on an unchanged isolated rerun (15.391 seconds). This timing
failure is recorded rather than counted as a clean combined-suite pass.

The responsive footer was then rebuilt and all five dedicated controls tests
passed again at a smaller 720×1600 display / 320 dpi (800 dp landscape width).
The original display size and density were restored afterward. The final debug
build, eight app JVM tests and lint passed (zero errors, nine warnings).

Verified on 2026-12-07: the current debug APK builds and installs successfully.
The full-screen playing surface shows the wood-and-felt table, five opponent
badges, centre deck/discard controls and the player's named 13-card hand.
Rules, Sort, room navigation and returning to portrait home were exercised.

A fresh six-player room was tested with one Android emulator and five scripted
local clients. Approval, readiness and Start succeeded. Each peer drew and
discarded; Android then drew from 13 to 14 cards, assigned a card to Group 1,
discarded back to 13 and received the correct final winner after the peers
dropped. All five opponent names were present in the Android UI. The screenshot
is saved at `docs/screenshots/online-table.png`.

The current source passed all 34 server tests, 17 domain JVM tests and eight app
JVM tests. Debug lint completed with no errors. This is a local emulator/server
check; public hosting and multiple physical phones have not been verified.

The updated isolated Android package passed 17 regular device tests. The separate
offline-restart test was then run in prepare and verify processes with a real
force-stop between them; both phases passed. This covers 18 distinct device tests
in total. Lint reported nine warnings. The current debug APK is
`app/build/outputs/apk/debug/app-debug.apk`; it uses the debug certificate, and
online rooms require the local development server.

## Table and card redesign — 2026-12-07

The follow-up realism check rebuilt and installed the final compact landscape
layout successfully. All 34 server tests and eight Android JVM tests passed.
Lint completed with zero errors and nine warnings. The emulator displayed the
complete table, bottom seat and all 13 card faces in landscape at 2856 × 1280.
Leaving the match restored the 1280 × 2856 portrait home screen. Pixel Launcher
and System UI freezes interrupted the initial attempt, then the rotation and
visual checks completed after dismissing those emulator dialogs.

The offline scoreboard now shows a row per player, scrollable round columns,
and a fixed Total column. The live table shows player seats around an oval,
a face-down deck, a face-up discard, and classic numbered and illustrated
card faces for the private hand.

The final Android build passed with 24 JVM tests, 17 emulator tests, and
zero lint errors (nine warnings). The six-player scorekeeper test verifies
that a saved round appears in the correct player's round and total cells.
All 34 server tests passed. A separate local smoke test completed 12 turns
with six scripted players and reached a final result.

The redesigned live table was exercised with one Android emulator and five
scripted guests on the local server. The host approved all five, marked ready
and started the game. The closed draw increased the Android hand from 13 to
14 cards. The UI automation exceeded the turn deadline before confirming a
discard on this build. The server returned the drawn card, applied 40 points
and displayed the final winner after the remaining drop actions.

After the final spacing adjustment, the debug build and lint passed again.
The emulator restored the six-seat result with all seat labels visible.
A separate two-player check on that APK then passed draw, card selection,
discard, turn handoff and winner display.

Development branch: `feature/online-rummy`, Android `1.2.0-dev` / code 3,
server protocol 2 / database schema 2. These results describe local verification,
not public release approval or a guarantee of production capacity.

| Check | Result |
| --- | --- |
| Server rules, six-client API, restart, idempotency, timers and security/operations | **34 tests passed** |
| Android JVM domain/history/ViewModel/recovery rules | **24 tests passed**, no failures/errors |
| Android emulator recovery, scorekeeper flows and local backup compatibility | **17 tests passed**, 90.241 seconds |
| Final debug + benchmark target + benchmark test APKs | **Build successful**, 3 minutes 15 seconds |
| Android debug lint | **0 errors, 9 warnings** |
| Local six-client staging exercise | **Passed**, 12 full turns then finished result; 66 HTTP requests, p50 4 ms / p95 8 ms |
| Live SQLite WAL backup and restore into a new database | **Passed**: exact hands, authenticated seat and draw receipt preserved; retry did not draw again |
| Dropped creation response + Android force-stop/relaunch | **Passed**: saved command confirmed into the existing lobby; no duplicate room/receipt |
| Public TLS edge, Linux service/timer, off-host rotation and alerts | **Not run**: deployment files prepared, no host selected |
| Six physical phones on different internet/mobile networks | **Not run**: devices/networks are not available here |

## Recovery evidence

A local-only proxy deliberately discarded the successful creation response after
the server committed it. Android displayed “Waiting for create room confirmation”
and retained the private request. The debug app was force-stopped. Restoring the
connection and reopening online play recovered the connected lobby, cleared the
pending banner and retained one seat. Aggregate database counts stayed at **two
rooms/two creation receipts** before and after recovery: one earlier six-client
smoke room and one Android recovery room. No tokens or private hands were printed.

The three Android recovery instrumentation tests check encrypted pending command
storage/recreation, rejection of modified ciphertext and protocol/card validation.
The nine scorekeeper UI tests and five backup tests also passed on the final
benchmark target. An initial run used a stale benchmark APK and those three new
tests failed with missing classes. Explicitly rebuilding **both target and test
APKs**, reinstalling and rerunning all 17 tests resolved that packaging issue.

The final Android settings disclosure describes server-side state/operator access
and retention. The Room scorekeeper schema was not changed. The nine existing lint
warnings remain; see `app/build/reports/lint-results-debug.html` after building.

## Repeat locally

Use Node 24.14.1 or a maintained newer 24.x patch:

```powershell
node --test server/test/*.test.mjs
node server/src/server.mjs
# Separate terminal; creates six synthetic guests and a test room:
node server/scripts/smoke.mjs http://127.0.0.1:8080
node server/scripts/healthcheck.mjs http://127.0.0.1:8080
```

With the Android SDK/JDK and test emulator available:

```powershell
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:assembleBenchmark :app:assembleBenchmarkAndroidTest :app:lintDebug --offline --max-workers=1
.\gradlew.bat :app:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rummyscore.app.OnlineRecoveryTest,com.rummyscore.app.GameFlowTest,com.rummyscore.app.GameBackupTest --offline --max-workers=1
```

Use the isolated `.benchmark` application for tests. Never clear or uninstall a
real user's application to work around a signature mismatch. Do not run UI tests
at the same time as manual emulator navigation.

## Acceptance still required

On the chosen staging host, validate Caddy/systemd files and HTTPS from a different
network, run the smoke script against that origin, perform an off-host restore
drill and trigger a monitoring alert. Exercise six physical phones (including the
Redmi target), background/resume, airplane mode, slow links, process termination,
clock/countdown behavior, session expiry and simultaneous actions. Measure latency,
memory/battery and server capacity on representative hardware. These local results
do not establish those measurements.

Before a public APK: supply an operator support/deletion contact, finish host backup
retention and alerts, resolve the reported application-ID registration/key issue,
embed the final HTTPS origin, sign with the existing owner key and verify the final
artifact/update path. No new owner-signed APK, GitHub push or live deployment was
performed in this work.
