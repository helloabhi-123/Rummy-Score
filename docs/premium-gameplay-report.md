# Premium gameplay redesign implementation report

## Change game in 1.3.0-preview.5

**Change game** is available from the practice table and winner dialog. The
chooser opens the practice menu, the online room screen, or the new scorekeeper
game form. An active practice hand remains available to resume. **Stay at table**
closes the chooser.

The emulator verified all three destinations and reopened the saved result.
The final focused Android checks passed for leaving an active hand without
sending a game move and for the practice results layout.

- APK `app/release/RummyScore-1.3.0-preview.5.apk`, versionCode 12.
- SHA-256 `55DC31A7C1E80779E2783B1D2682A43C3BAE946D9ECAFD0593754EBA00AC274E`.

## Preview.6 checks before the GitHub push

On 2026-12-12, a fresh run passed 27 app and 20 domain unit tests, plus all
64 server tests. A separate local room completed 12 turns and reached a final
result with six test clients. The Android regression used an isolated Pixel
emulator. The narrow-screen check led to two fixes: compact tables use less
space between the piles and move Show hand below nearby player labels, and the
Change game chooser arranges its destinations side by side on wider screens.
A practice restart test now verifies the saved outcome and balance when the
computer happens to win after resuming a random deal.

Preview.6 passed all 43 Android regression tests and all 12 layout checks
across 16:9 and 20:9 at 1.3× text
scale. All three airplane-mode practice checks passed, including computer
victory and saved-turn restoration. The database suite passed seven tests,
and the saved scorekeeper game retained its scores after an offline force-stop.

The final scorekeeper scrolling sample recorded 243 frames with a median of
17.81 ms on the emulator. Redmi performance and public-server multiplayer on
physical phones still need verification.

- APK `app/release/RummyScore-1.3.0-preview.6.apk`, versionCode 13.
- SHA-256 `D0BB54A2E3F898C6C83B5B0434B41A1A9E01D9F3728EED7C8E785362B02D7E62`.

## Practice results in 1.3.0-preview.4

The practice menu now uses the game's navy and gold styling. Completed hands
show the outcome, penalty, coin change, and revealed cards in their own panel.
The final hand wraps into rows. Landscape uses side-by-side balance and result
panels when space allows.

The emulator test passed in portrait and landscape. It checked all 13 cards
and the review and replay actions. The saved practice result was also opened
on the desktop emulator for visual review.
[Practice results screenshot](screenshots/practice-menu-preview.png)

- APK `app/release/RummyScore-1.3.0-preview.4.apk`, versionCode 11.
- SHA-256 `0EC2A5688DECAC385C8F35AD3B979C05E3E1C1E6C666AC5EA0AB47F5BC0CA78C`.

## Clearer cards and direct grouping in 1.3.0-preview.3

The Points Rummy and practice tables use larger center cards with bold,
high-contrast ranks and suits. The closed pile uses the same larger dimensions.
Tap the cards you want to combine, then use **Group** at the lower right. The
button shows the selection count. Grouping multiple cards uses an available
group, and the menu lets you choose a destination when all four are in use.
Group validation and points update as soon as the cards move.

All 15 focused emulator checks passed, including button placement after three
taps, grouping, card movement, both draw piles, discard and declaration.
The saved practice hand was reopened for manual play.

- APK `app/release/RummyScore-1.3.0-preview.3.apk`, versionCode 10.
- SHA-256 `409D311814A1257C6DC214330D59294AB241A7BD46BC84F13D15663091BECCA0`.

### Full Preview.3 regression

On 2026-12-11 the exact packaged APK was installed in an isolated, read-only
Pixel emulator session. Some fixtures reset game and practice data, so the test
session used a temporary copy.

| Step | Result |
|---|---|
| 1. App and domain rules | 27 app and 20 domain unit tests passed on a fresh run |
| 2. Local multiplayer | 64 server tests passed. Coverage included 2–6 players in Points and Classic Rummy, scoring, turn order, and reconnects |
| 3. Android gameplay and scorekeeper | 41 passed. Covered tap grouping, open and closed pile gestures, discard, declaration, Classic melds, both player and computer wins, Pool 101/201, backup, and lobby recovery |
| 4. Database and restart | 7 database tests passed. A saved scorekeeper game retained its round and totals after a force-stop in airplane mode |
| 5. Offline practice | 3 checks passed in airplane mode, including a valid computer win and practice persistence |
| 6. Landscape layouts | 16 checks passed across 16:9, 18:9, 19.5:9 and 20:9. The last two used 1.3× text scale |

The scroll test recorded 148 frames with a median of 91.56 ms on the
software-rendered emulator. It met the frame-sampling requirement. That
measurement cannot establish Redmi performance or be compared directly with
the previous run using host graphics. Multiplayer over a public service on
physical phones remains unverified.

Results are recorded in `.tools/preview3-regression-*.log` and
`.tools/preview3-aspect-*.log`.

## Touch card controls in 1.3.0-preview.2

Touch a card and slide it to a different position in the hand. Cards can move
within or between groups. Classic Rummy also supports reordering its hand.
In Points Rummy and offline practice, drag either available pile to the hand
to draw, drag a held card to the open pile to discard, or drag it to **Show hand**
to review a declaration. Show hand still asks for confirmation. The usual tap
controls are also available.

Group labels show the value and penalty of the arranged cards. The hand
penalty previews the current arrangement of 13 cards, excluding the selected
discard after a draw. **Best** shows the lowest penalty the existing solver
can find. The game still checks and settles declarations using its normal rules.

The Preview built and installed over the previous Preview on the Pixel emulator.
All 14 focused Android checks passed, including swipes in both directions,
moving between groups, both draw piles, an outside release that does nothing,
discarding the exact card, and confirmation and scoring after a Show hand drop.
The layout regression covered hands of 13 and 14 cards with two through six seats.

- APK `app/release/RummyScore-1.3.0-preview.2.apk`, versionCode 9.
- SHA-256 `397568BB8E2622DA5DD74776D5208172574DC2862388DD2CECC36561EC391DF0`.
- Verified APK Signature Scheme v2 with the existing Preview certificate.

### Full Preview.2 regression

The APK above was installed on the Pixel emulator and tested on 2026-12-11.
The Classic gesture check was added to the test APK only.

| Check | Result |
|---|---|
| Android regression suite | 40 passed, covering gestures, scorekeeper, backups, lobby and reconnect screens, practice and winner results |
| Classic hand | Reordered a card with a swipe, then verified the exact card IDs used for meld and discard |
| App and domain unit checks | 27 app and 20 domain tests passed |
| Local server | 64 passed, including Points and Classic rooms for 2–6 players, turn order, scoring, and recovery |
| Room database | 7 passed |
| Saved scorekeeper game in airplane mode | Saved round and totals survived an app force-stop and reopen |
| Practice in airplane mode | 3 passed, including practice persistence and a valid computer win |
| Landscape layouts | 16 checks passed across 16:9, 18:9, 19.5:9 and 20:9. The last two also used 1.3× text scale |
| Scorekeeper performance on the idle emulator | 259 sampled scroll frames, median 28.79 ms per frame, and median 3.19 ms to save a round |

Server tests use local HTTP clients, and Android room layouts use test fixtures.
A public service and physical phones are still needed to test multiplayer across
real devices. The idle emulator's scrolling result improved from 58.51 ms during
the full suite while the test APK was building. The idle result is still above
the 16.67 ms frame budget for 60 fps. Scrolling performance on a physical Redmi
remains unmeasured.

Run logs are in `.tools/preview2-*.log`.

The original redesign verification below describes 1.3.0-preview.1.

Updated 2026-12-11. Target: **1.3.0-preview.1**, versionCode **8**.

## Implemented experience

- Original illustrated dealer with verified transparent PNG alpha, original
  navy gaming-room artwork, and a separately drawn interactive turquoise felt
  table. The native table has layered padded rails, gold edging, felt fibres,
  radial light and inner shadows. Background art fills the screen; controls and
  cards respect the display cutout. Images preserve their aspect ratios.
- Compact gold navigation, live mode/hand information, actual demo balance,
  score-sheet icon, help and table settings. Real participants are seated around
  the table; smaller games do not show empty avatars. The current player's
  badge sits above the hand. Practice participants are labelled as practice.
- Fitted hand geometry shows all 13 or 14 cards without horizontal scrolling.
  Controlled overlap preserves rank/suit corners and gaps separate groups.
  Physical card IDs retain selection and arrangement. Compact displays use a
  group menu and movement icons instead of overflowing action rows.
- Pure/impure sequences and sets come from the existing validator. Invalid
  sequences/sets are labelled diagnostically and coloured red; ungrouped cards
  are neutral. Group values, penalty contributions and capped hand estimates
  remain real calculations. No label in the reference was copied as a valid
  result without validation.
- Lightweight deal/draw entrances, selected-card lift, stable-key sorting and
  grouping movement, drag, discard flight, published-discard reveal, active-turn
  transitions and winner entrance/confetti. The animation preference disables
  this motion. Dealer idle/blinking animations were optional and are not added.
- Countdown progress and warning colours use the server's deadline and monotonic
  elapsed time. Untimed practice and rooms without a deadline do not get an
  invented timer. Inactive avatars do not animate unused countdown progress.
- Persisted table settings control effects, original background music, haptics,
  motion and dealer visibility. Music releases on leaving/backgrounding the
  table, and native audio resources release on disposal. Default music, effects
  and haptics are off. Sounds come from actual game-state changes; button clicks
  respect the effect preference. Original WAVs are reproducible with the script.
- Live score sheet shows real current/previous round points, locally observed
  completed rounds, totals, ranks, avatars and winner status. Repeated snapshots
  update the same round instead of adding points twice. Classic uses its server
  total-won ordering. Standard Points winners still require valid declarations;
  displayed cumulative totals do not invent a new match-ending rule.
- Existing manual lowest-score scorekeeper, tie/elimination handling and saved
  round editing remain intact, with an aligned navy/teal/gold table palette.
  Winner dialogs use real results and profile art where available. Classic keeps
  its distinct meld/layoff controls, with the shared room/table, fitted cards,
  score sheet, feedback and applicable settings.

## New reusable source files

Under `app/src/main/java/com/rummyscore/app/online/`:

- `PremiumTableScene.kt`: palette, physical table, seats, server clock, actions.
- `GameplayExperience.kt`: persisted preferences, settings, audio and haptics.
- `FittedHandGeometry.kt`: pure fitted-card width/stride calculation.
- `CardFlight.kt`: discard animation using actual card/pile bounds.
- `LiveScoreSheet.kt`: observed-round persistence and live score presentation.
- `GroupValidationLabel.kt`: diagnostic labels without changing rule outcomes.

New tests: `FittedHandGeometryTest.kt`, `PremiumGameplayTest.kt`.
New reproduction script: `scripts/generate-table-audio.cjs`.

## Modified files

- `online/ImmersiveRummyTable.kt`: integrated layout and existing action routing.
- `online/GroupedHandRow.kt`: fitted hand, stable keys, motion and group strips.
- `online/PlayingCardArt.kt`: reusable original blue vector card back.
- `online/ClassicTable.kt`: shared visuals, fitted cards and applicable controls.
- `online/OnlineScreen.kt`, `practice/PracticeScreen.kt`: result profile images.
- `ui/components/GameResultsDialog.kt`: navy palette, reduced motion, entrance.
- `ui/feature/RummyScoreTable.kt`: aligned palette; scoring remains unchanged.
- `PlayerTableControlsTest.kt`, `WinnerPresentationTest.kt`: updated navigation
  and fixed-layout interaction checks.
- `app/build.gradle.kts`: version metadata.
- `docs/device-release-checks.md`: current upgrade version.

## New assets and provenance

- `drawable-nodpi/premium_dealer.png`: original transparent dealer.
- `drawable-nodpi/premium_room.png`: original separate gaming-room backdrop.
- `drawable/premium_card_back.xml`: original scalable blue/gold pattern.
- `raw/table_{tap,deal,draw,discard,turn,warning,win,ambient}.wav`: eight original
  generated audio resources. No third-party music was copied.

The dealer/room were generated with the built-in image tool and the imagegen
skill. Complete prompts and source notes are in
[premium-gameplay-art.md](../assets/premium-gameplay-art.md). Existing traditional
face/Joker assets and trophy artwork are reused. This is a native interactive
screen, not a screenshot used as a background.

## Build and verification

Verified locally on 2026-12-11:

| Check | Result |
|---|---|
| Android app JVM tests | 27 passed |
| Domain JVM tests | 20 passed |
| Server tests | 64 passed |
| Room database instrumentation | 7 passed |
| Android regression suite | 37 of 38 passed initially; the remaining scrolling benchmark passed on rerun after clearing an emulator System UI ANR dialog |
| Preview and Android test APK builds | Passed |
| 16:9, 18:9, 19.5:9 and 20:9 layout matrix | All 16 checks passed; 19.5:9 and 20:9 also tested at 1.3 font scale |
| Offline saved-game process restart | Prepare and verify phases both passed, with an external force-stop between them |
| Final Android lint | Build successful; 0 errors, 13 warnings |
| Whitespace validation | `git diff --check` passed |

The 38-test Android suite covers backups, game flows, lobbies, recovery/setup,
table controls, practice persistence, both human and computer victories, manual
pool winners, fitted cards, live scores, preferences and real deadline timers.
The first scrolling attempt collected zero frames because the emulator's own
"System UI isn't responding" dialog blocked screen-level swipes. After closing
that system dialog, the unchanged benchmark passed with 231 frames, median frame
time 30.88 ms, median save time 13.29 ms (20 saves), maximum save time 74.78 ms,
and total PSS 71,787 KiB. This is an emulator sample of the scorekeeper workload,
not a device performance guarantee or a gaming-table frame-rate measurement.

Early testing caught the open-pile caption's missing click target and selection
of offscreen settings/avatar options. The caption now uses the same legal-draw
action as the card; tests scroll settings before choosing options. The countdown
test now allows a realistic deadline interval, and inactive avatars no longer
animate unused countdown progress. Final screenshot review also caught the
upper seat's status overlapping Show hand in six-player mode. That seat now
uses a safe upper offset; the aspect matrix was repeated after the adjustment.

Detailed execution evidence is retained locally in `.tools/premium-dec11-*.log`.
The aspect matrix is recorded in `.tools/premium-aspect-*.log`. Each aspect runs
all four premium tests, including every 2–6 player count with both 13- and
14-card hands, settings/persistence, completed scores and the real timer.

Lint warnings cover dependency/catalog maintenance, an existing Classic mutable
collection-state declaration, an obsolete resource qualifier, two retained unused
images and two suggestions to use deferred offset lambdas for animated hand
placement. These are not zero-warning results; the animation optimizations are
potential follow-up work alongside real-phone profiling. Full details are in
`app/build/reports/lint-results-benchmark.html` and its `.txt` companion.

The final seat-offset-only adjustment rebuilt successfully and passed the entire
four-aspect premium matrix plus the six-seat placement test. Screenshot capture
tests wait for actual surface presentation; the pictures are unedited emulator
captures. Temporary display overrides, font scale and tutorial settings were
restored; the emulator started for these checks was shut down before final lint.

## Installable artifact

- File: `app/release/RummyScore-1.3.0-preview.1.apk`.
- Label: **RummyScore Preview**; package: `com.rummyscore.app.benchmark`.
- Version: **1.3.0-preview.1**, versionCode **8**; Android **8.0+**.
- Universal APK: ARM64, ARMv7, x86 and x86_64; **26,953,022 bytes**.
- APK Signature Scheme v2 verification passed. This Preview uses the existing
  Android debug certificate, not an owner's production signing key.
- SHA-256: `2612DD6DA8703331E66FEEABF160A7C18801A2F1C0D34B50553028B945E35E85`.
- Signing certificate SHA-256:
  `0adc44c1c57cf37feabff08d1425e6e09f365909d103d753b5f03cc76b24796d`.

Install over the existing **RummyScore Preview** without uninstalling it. It
coexists with the older owner-signed RummyScore app and does not migrate that
separate app's data. The older `app/release/app-release.apk` is not this update.

## Actual emulator captures

- [Grouped playing table](screenshots/premium-playing-table.png)
- [Six-player seating](screenshots/premium-six-player.png)
- [Live score sheet](screenshots/premium-live-score.png)
- [Computer wins by a valid declaration](screenshots/premium-computer-winner.png)
- [Completed manual pool match](screenshots/premium-winner.png)

The playing/winner captures use real local test flows. The six-seat and live-score
captures use deterministic UI fixtures; they do not prove public-server play.

## Practical limits

- Online history includes completed snapshots received by this phone. It cannot
  reconstruct rounds missed while disconnected because the existing service
  protocol does not return a full historical ledger. The score sheet discloses
  this; no missing score is fabricated. The manual scorekeeper remains the full
  source for its own locally stored matches.
- Public-server multiplayer, Redmi frame timing, audible sound quality and
  physical haptic feel need the real phone/service. Functional emulator results
  do not establish a 60 fps guarantee on every device.
- The installable Preview updates `com.rummyscore.app.benchmark`, separately from
  the older owner-signed app. Production signing and an owner-signed upgrade
  preserving saved data remain dependent on the owner's private key setup.
