# Computer practice and card readability follow-up

Prepared 2026-12-10 for RummyScore Preview 1.2.0-preview.3, versionCode 5.

## Changes

The computer previously examined only the four highest-value discards plus the
last card. A winning arrangement could be missed when it required discarding
another card. It also considered a visible pickup only when capped penalty
points decreased, overlooking improvements at the same score.

The planner now evaluates every legal discard. It prioritizes complete valid
declarations, then penalty, ungrouped-card count and useful sequence/set
neighbours. Visible pickups use the same comparison and prioritize a valid win.
An open pickup cannot be discarded immediately. The planner sees only its own
hand, wild rank and visible discard; it never inspects the human hand or closed
stock to choose a move. Both sides retain the same declaration and scoring rules.
This improves play without forcing a win for either side or promising a fixed
win percentage. Shuffling remains random.

Hand cards have a larger responsive height, a wider hand area and an earlier
position on the table. Horizontal scrolling keeps the full hand accessible.
Extra space above cards prevents selection lift from covering group values.
Bottom controls remain outside the hand. Draw and discard controls move upward
to preserve room for the enlarged hand.

## Verification

- App JVM suite: **24 passed**, including all eight practice-rule tests. New
  regressions cover a winning low-card discard, a winning visible pickup,
  unchanged opponent cards and the open-pickup discard restriction.
- The 12 focused emulator scenarios passed across the regression run and its
  corrected single-test rerun: actual computer declaration and victory popup,
  human declaration, coin settlement, saved turns/wallet, dragging and group
  controls. The first run's readability assertion incorrectly included fully
  offscreen cards with empty bounds; it now checks visible cards and passed.
- APK and instrumentation build succeeded. Lint: **zero errors, ten warnings**
  (the existing dependency/catalog, resource and ClassicTable warnings).
- Smaller-screen regression: **ten passed** at 1080x2400, density 440 and
  font scale 1.3. Visible-card minimum height and footer separation passed.
  Original size, density and text scale were restored after the run.
- Actual emulator captures: [larger hand cards](screenshots/larger-hand-cards.png)
  and [computer wins](screenshots/computer-winner.png). The computer's penalty
  against the human is calculated from the real remaining hand, and the wallet
  is checked against that result.

## Updated APK

`app/release/RummyScore-1.2.0-preview.3.apk`

- Package `com.rummyscore.app.benchmark`, versionCode **5**, label
  **RummyScore Preview**. Install over the previous Preview without uninstalling.
- APK signature verified; same certificate as Preview .2. It remains a
  debug-key-signed, non-debuggable Preview, separate from the owner-signed app.
- Size **23,627,590 bytes**.
- SHA-256 `2D1D9C2E8CF8DED1A9AB63CA6E430688411B5141463A4771A93E14DA427A13C8`.

Physical Redmi checks, public multiplayer and owner-signed production upgrades
remain outside the local emulator verification.
