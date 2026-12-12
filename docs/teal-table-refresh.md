# Teal rummy table refresh

Prepared 2026-12-10 for Preview 1.2.0-preview.5, versionCode 7.

The supplied screenshot guided the teal oval felt, layered blue rail and navy
surroundings. The layout uses the app's own card and profile artwork. Existing
practice balances, room codes and server turn deadlines remain the source of
displayed values.

Connected card groups retain stable physical-card keys, manual ordering,
selection lift and drag controls. Group classifications now appear on coloured
strips below the cards: validated groups are green, incomplete groups amber,
and ungrouped cards neutral blue. Labels use the actual rule validator, rather
than copying the reference's example classifications. Raw card values and group
penalties remain visible. All strips have a common minimum height to align the
cards across groups.

Five- and six-player games place opponents around the upper and side perimeter.
The hand narrows centrally to leave room for side seats, retaining horizontal
scrolling. Two-to-four-player games retain upper seats. The active-turn badge
highlights the player and shows the real online deadline. Offline practice shows
Computer thinking while the computer is processing, with no fabricated timer.

## Verification

The APK and matching instrumentation package compiled successfully. Preview .5
installed over the previous Preview on the emulator. Game rules, AI decisions,
wallet settlement, database schema and server protocol were not changed by this
visual refresh.

Artifact: `app/release/RummyScore-1.2.0-preview.5.apk`.

- Package `com.rummyscore.app.benchmark`, versionCode 7, Android 8.0 or later.
- Label **RummyScore Preview**. Signature verified; same Preview certificate.
- Debug-key-signed, non-debuggable Preview; separate from the owner-signed app.
- Size: 23,627,590 bytes.
- SHA-256: `9451BCF77DA238971339EEE16B97A7110DD121F8BE54F66C762723C2C38225E0`.

The full Android regression passed **34 tests**. Screenshot review then found a
small top-center player-label/pile overlap. Central pile spacing was adjusted
and a collision assertion added. The countdown is also hidden when a room has
no server deadline, instead of displaying an invented zero-second countdown.
The final affected-screen rerun passed **12 tests**, covering table navigation,
group editing, dragging, position stability, six-player seating/pile separation,
declarations and winner dialogs. Actual practice-table capture:
[teal-grouped-table.png](screenshots/teal-grouped-table.png).
The six-seat render is a local test fixture, not evidence of six real phones
connected through a public server.

The final smaller-screen run passed **12 tests** at 1080x2400, density 440 and
font scale 1.3, including the strengthened seat/pile separation assertion,
stable positions, card controls, readable card bounds and winner flows.
Original display size, density and text scale were restored after the run.
Evidence logs are retained under `.tools/dec10-teal-*.log`.

Physical Redmi performance, multiplayer through a public service and the
owner-signed production upgrade still need those resources. The previous
emulator workload's scrolling result is documented in table-layout-refresh.md;
this visual update is not a claim that real-phone frame timing is verified.
