# Reference-style rummy table

Historical refresh report. The latest redesign, screenshots and APK metadata are
in [premium-gameplay-report.md](premium-gameplay-report.md).

Prepared 2026-12-10 for RummyScore Preview 1.2.0-preview.4, versionCode 6.

The supplied screenshot guided the arrangement. The existing wood rail surrounds
a brighter green oval playing surface. Opponent portraits sit across the upper
edge with names, actual card counts, active-turn highlighting and decorative
face-down cards. Opponent card faces remain private.

Draw and open-discard piles remain in the center beside an identified finish
slot. Show hand still opens the existing declaration confirmation and uses the
same scoring rules. It cannot bypass turn, grouping or declaration validation.

Cards within each group now overlap by one quarter of their width. Clear gaps
separate groups, and the hand scrolls horizontally when needed. Existing
selection, group labels, penalty details, drag, move and sort controls remain.
Stable physical-card keys and ordering keep the hand in place during busy/turn
updates. A drawn card is appended; cards move when the player sorts, moves them,
changes groups or applies suggested groups. Selected and dragged cards render
above their neighbours without shifting the row.

## Verification and artifact

Installable APK: `app/release/RummyScore-1.2.0-preview.4.apk`.

- Package `com.rummyscore.app.benchmark`; label **RummyScore Preview**.
- VersionCode **6**, versionName **1.2.0-preview.4**, Android 8.0 or later.
- Signature verified; same Preview signing certificate as preview.3. This is a
  debug-key-signed, non-debuggable Preview, not an owner-signed production APK.
- Size **23,627,590 bytes**.
- SHA-256 `1658543343277FEECCD043BEE599D622F2B2B2BDB6A9A55E4D778CB58C31FC00`.

Server regressions: **64 passed**. Database instrumentation: **seven passed**.
App unit tests: **24 passed**; domain unit tests: **20 passed**.

The emulator's saved-game workload used six players, 23 rounds and 101 games.
Across 20 save samples, median save time was 4.55 ms and maximum 32.33 ms.
Median scrolling frame time was 39.52 ms across 200 frames, slower than the
16.67 ms budget for 60 fps. These measurements came from an unminified emulator
build while build checks ran on the PC; they do not establish smooth performance
on the Redmi. The earlier physical-device performance check remains pending.

- Full Android regression: **33 passed**, including stable positions across turn
  updates/new draws, grouping/ungrouping, drag/move/sort, legal pile actions,
  declarations, human/computer wins, wallet persistence, backup, scorekeeper
  completion/correction, room invitations and session recovery.
- Offline force-stop workflow: preparation and post-restart verification each
  passed. Saved player names, round count and points survived process restart.
- Smaller-screen regression: **11 passed** at 1080x2400, density 440 and font
  scale 1.3. Card-size, footer separation, stable positions, card controls and
  winner flows passed. Original display size, density and text scale were
  restored afterward.
- Build and lint completed successfully: **zero lint errors, ten warnings**.
  Warnings concern existing dependency/catalog maintenance, resource qualifiers,
  an unused image and the separate ClassicTable collection-state declaration.
- Actual emulator screenshot:
  [connected-table-preview4.png](screenshots/connected-table-preview4.png).
- Evidence logs are retained under `.tools/dec10-table-*.log`.

Real Redmi performance, public-server multiplayer
and owner-signed production upgrades still require the phone, hosting and owner
signing configuration. This Preview installs over the previous RummyScore
Preview and remains separate from the older owner-signed RummyScore app.
