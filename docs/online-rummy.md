# Online Rummy development version

## Classic Rummy

Choose **Create Classic Rummy room**, invite friends with the room code, approve their seats and start when everyone is ready. The host deals first. The seat to the dealer's left takes the first turn.

The game deals one standard deck, with ten cards each for two players, seven each for three or four, and six each for five or six. On your turn, draw one card, optionally put down matching cards or extend a table meld, then discard. To meld, tap the cards and choose **Lay down meld**. To lay off, select cards and tap the table meld they extend. Emptying your hand ends the hand immediately. The host can deal another hand with cumulative points.

Classic uses low aces, no turn timeout and points scoring. The stock is replenished by turning over the discard pile in order. The winner receives the other remaining hand values, doubled when going rummy. The two-player winner deals next. At larger tables the dealer moves one seat clockwise. [Bicycle's Rummy rules](https://bicyclecards.com/how-to-play/rummy-rum)

The following 13-card rules apply to Points rooms.


Branch: `feature/online-rummy`. Android version: `1.2.0-dev`, code 3. The scorekeeper remains available, with a new **Play cards online · Private room** entry on Home. This implements the first ten development steps as a local, runnable client/server prototype. No public server has been deployed. Six simulated HTTP players are tested; six physical phones over the internet have not yet been verified.

## 1. Rules contract: indian13-points-v1

This is an explicit starting house ruleset, not a claim that every Rummy service uses identical rules. Confirm it with the owner before a public release. The initial playable mode is one Points round per room; Pool 101/201 and accumulated multi-round online matches are not implemented.

- 2–6 players, two distinct 52-card decks plus one printed joker in each deck: 106 physical cards.
- Cryptographic Fisher–Yates shuffle, 13 cards per player. The creator occupies seat zero; seat one takes the first turn. No rotating dealer is needed for a single-round room.
- One card is removed as the visible joker indicator. All cards of its rank are wild. A printed-joker indicator makes aces wild. Printed jokers are always wild.
- Start each turn by drawing from the closed deck or taking the visible discard, then discard one card. A visible joker cannot be picked from the discard pile. A picked discard cannot immediately be returned, including as a declaration discard.
- A sequence contains at least three cards of one suit in consecutive ranks. Ace may be low or high; no K–A–2 wrapping. A pure sequence has no substitutions; a wild-rank card can keep its printed rank in a pure sequence.
- An impure sequence has at least two non-wild natural cards; jokers fill missing positions. A set has three or four cards with one natural rank and distinct natural suits, with at least two non-wild natural cards. Wild-rank cards are treated as substitutes in impure sequences and sets. Duplicate copies of the same suit/rank cannot create a valid set or sequence.
- A declaration discards one of 14 held cards, then partitions every remaining physical card exactly once into valid groups. At least two groups must be sequences and at least one must be pure.
- A valid declaration wins. An invalid declaration costs 80 and removes that player from the round. Voluntary drops cost 40 and are allowed on the player's turn before drawing. There is no special 20-point first drop in this rules version.
- The last non-dropped player wins automatically. Winner receives zero. Other active players receive their minimum unmatched-card penalty, capped at 80. Without a pure sequence all cards count; one pure sequence may be excluded, and other melds become excludable once two sequences including a pure sequence exist. Jokers score zero; aces and face cards score 10; number cards score their rank.
- When the closed pile empties, recycle and securely shuffle all but the top visible discard. Step 11 adds a 60-second whole-turn deadline; drawing and reconnecting do not reset it. A timed-out player drops for 40 points. If they already drew, return that exact card to its source first; a returned closed-pile card is securely shuffled into that pile so the player cannot predict the next draw. Room inactivity expiry is 24 hours; private sessions expire after seven days.

## 2. Architecture

Android Compose → authenticated HTTP JSON / long polling → Node.js 24.14.1 + SQLite server.

The server owns the deck, all hands, turn order, rules and results. The room creator is a lobby organizer, not the authority for gameplay. HTTP long polling waits up to 20 seconds for changes and returns a fresh authorized snapshot. It provides live updates without an external WebSocket dependency. Production clients accept HTTPS only. A future transport can use the same versioned commands and views.

SQLite is a deliberate single-instance development choice. It avoids an unverified remote dependency and is not a claim that this prototype scales horizontally. Node 24's built-in `node:sqlite` is experimental; pin/test that runtime. Use persistent storage and a database migration/backup plan before deployment. PostgreSQL is a future option, not something already integrated.

## 3. Development isolation

The feature lives on `feature/online-rummy`. Existing Room scorekeeper tables and migrations were not changed. Signing keys, local sessions, server databases and generated APKs stay out of Git. No code or APK was pushed/published as part of this implementation.

## 4. Server database

`server/src/store.mjs` creates schema version 2 and migrates existing version-1 databases without deleting their players, rooms, hands, sessions or receipts:

| Table | Stored data |
| --- | --- |
| players | Opaque ID, display name, creation time |
| sessions | SHA-256 digest of a random 256-bit bearer token, player ID, expiry |
| rooms | Code, creator, version, phase, timestamp and private recovery snapshot |
| room_players | Membership, seat, approval and ready state |
| matches | Rule version, round status, winner and penalties |
| actions | Accepted request identities, canonical payload hashes, resulting versions and action types |
| room_creations | Durable creation-request identities mapped to their original rooms |
| room_events | Persisted timeout/restart events and resulting state versions |

Every accepted mutation and its idempotency receipt are committed in one SQLite transaction. Full hands/deck reside only in server-private room snapshots. There is no direct database API for phones. Room and match data are now server-side for online mode; the old device-only privacy statement applies only to offline scorekeeping.

## 5. Player identity

Players create a guest session using a 1–24 character display name. A bearer token authenticates subsequent requests; knowing a name or room code cannot recover another player's seat. Android encrypts session credentials using an Android Keystore AES-GCM key, persists them in app-private preferences and excludes them from backup. Display names are not unique identities. This is guest authentication, not verified accounts or cross-device account recovery.

## 6–7. Rooms and connectivity

Six-character random room codes use letters/digits without ambiguous characters. The creator approves/removes guests, everyone marks ready, and only the creator starts a room containing 2–6 approved, ready players. Pending seats count against the six-seat limit. New players cannot join after start; authenticated existing members can reconnect. Lobby guests can leave through the API. The app's Return to rooms action deliberately keeps the seat and saved code for resuming. The creator can close an unstarted lobby with confirmation, invalidating its code and freeing the active-room quota. Guests observing a closed/expired room receive HTTP 410 and return to the room menu.

The integration suite opens six independent sessions, fills a room, rejects a seventh session, exercises approval/readiness/start, checks private hands, advances a turn, tests duplicate and stale actions and observes a long-poll update. It also tests removed-player access and persisted credentials after database restart. This is a local six-client protocol test, not a real internet/device acceptance test.

## 8–9. Engine and server authority

`server/src/engine.mjs` implements secure shuffling, dealing, draw/discard/recycling, grouping validation, declarations, drops and minimum-penalty scoring. Physical IDs distinguish identical cards from different decks. Card conservation is checked after every move. The server checks membership, turn, stage, physical card ownership, request identity and expected state version. An explicit response allowlist exposes only the requester's hand, public pile information, turn/status and player summaries. It never serializes all hands, deck order, private tokens or internal snapshots.

## 10. Android interface

Players can edit their display name and choose the RummyScore logo, King, Queen
or initials from the room menu, lobby or the table's Profile button. Pictures
are bundled artwork identifiers, not uploaded photos or external image URLs.
The authenticated `/v1/profile` endpoint updates only the caller's profile and
current room snapshots; other members receive the change through their normal
room updates. Existing seats, private cards and turn deadlines are preserved.
Database schema 3 adds `player_profiles` and upgrades schema 1/2 in place. Backups
from schema 2 remain accepted and are upgraded on the next server startup.

The new screen covers guest identity, room creation/code entry, sharing codes, approval, readiness, lobby locking, a six-seat summary, joker/piles, sortable private cards, selecting/assigning cards to four groups, drawing, discarding, declaration confirmation, drops, results and reconnecting. Group assignments survive activity state restoration. The app polls only while the online screen is started and rejects snapshots older than the currently displayed state.

## 11. Synchronization, deadlines and recovery

The client and server now use protocol **2**. Upgrade them together. Health/session/room responses identify the protocol. Game-changing actions require a UUID, expected room version and immutable action body. Canonical SHA-256 hashes bind action receipts to both the version and payload. Identical retries receive the exact `ackRequestId` and the latest permitted snapshot; changing a payload under the same UUID returns HTTP 409 / `REQUEST_ID_REUSED`. Version conflicts return 409 / `STALE_VERSION`; no automatic move is resubmitted under a new version. Legacy schema-1 receipts are preserved and reject uncheckable replays with `LEGACY_RECEIPT` rather than applying them twice.

Android commits an encrypted pending command before sending its first mutation. Room creation is also idempotent, so losing its response does not strand a new room or consume the room quota repeatedly. Uncertain commands retain their UUID and body across activity/app restarts. Polling and manual confirmation are serialized by a mutex. Only a matching server acknowledgement clears the queue; temporary failures retry with bounded exponential delay and jitter. Other move, room and identity controls stay disabled while confirmation is uncertain. HTTP 408/429/5xx and transport failures retry; definite validation/version failures refresh state and let the player decide on a new action. Expired credentials stop automatic retries; the user must explicitly confirm ending that expired session, with a warning that an uncertain move may already have been applied.

Every resync uses a complete **private** snapshot, not an unreliable sequence of patches. The client checks player/room identity, state version and equal-version server timestamps before replacement. Old-room poll generations are invalidated on navigation/session changes. Incoming hand IDs, membership and timer fields are validated so a malformed response cannot reach card rendering. A server rejection never lets the client infer or replace another player's private hand.

The default policy gives **60 seconds for an entire turn**, not 60 seconds each for drawing and discarding. A persisted deadline is indexed in SQLite. A one-second scheduler applies timeouts independently of phones; GET/actions also enforce due deadlines before serving/accepting state. A timeout is one atomic event: unwind any fourteenth card, apply a 40-point drop, advance the turn or finish the round, increment the state version and persist the public reason. Repeated ticks cannot apply it again. A missed update is repaired by the next snapshot, and timeout events wake active long polls. Disconnected phones do not pause or reset deadlines, and a disconnected room creator is not a server failure.

On **server startup**, active rounds keep their exact cards and grants the current turn at least **90 seconds** to reconnect. The recovery event, extended deadline and incremented version are committed before requests are served. Offline elapsed time is not replayed as a cascade of penalties. Newly reached turns receive the normal 60 seconds. Older active snapshots are assigned the recovery policy during migration. Future database schema versions are rejected. This supports one authoritative server instance; running multiple writers against the same file is unsupported.

The UI countdown is based on `serverNow`, `deadlineAt` and Android monotonic elapsed time; changing a phone's wall clock cannot extend a turn. It is a display estimate: the server alone decides expiration. The screen shows pending confirmation, timed-out players and server recovery. Once the local countdown reaches zero, it waits for server confirmation rather than locally applying a penalty.

## Run and connect locally

Requires Node **24.14.1** and the existing Android toolchain. No npm packages or external database installation are needed.

From the repository root:

```powershell
node --test server/test/*.test.mjs
node server/src/server.mjs
```

The server binds `127.0.0.1:8080`; the private database is `server/var/rummy.db` (ignored). In an Android emulator, run the debug app and open **Play cards online**. The development server address defaults to `http://10.0.2.2:8080`.

For a USB debugging phone:

```powershell
adb reverse tcp:8080 tcp:8080
```

Use `http://127.0.0.1:8080` in the debug app. Do not uninstall an owner-signed installation to install a differently signed debug build without first protecting its games. Use a test device/profile instead.

Production configuration (after deployment):

```powershell
.\gradlew.bat :app:assembleRelease -PrummyServerUrl=https://YOUR-GAME-SERVER -PrequireReleaseSigning=true
```

The HTTPS origin is embedded at build time. Release builds with no configured origin display an unavailable-service message rather than pointing users at an unrelated or pretend service. The local HTTP exceptions exist only in the debug manifest, for emulator/loopback hosts. Never put tokens or signing passwords in URLs/build flags.

## Playing on the native table

Choose your own table name when creating a guest session. Temporary names such as
RecoveryTest are local test data, not a built-in account or an app brand.
Create a room and share its code. Friends must connect to the **same game service**;
the emulator address `10.0.2.2` is only for local PC development, not remote phones.

The room creator approves guests. Each approved player taps **I'm ready**; their
status becomes **Ready to play** and the button becomes **Cancel readiness**.
The creator can start only after **2–6 players are approved and all are ready**.
The lobby now explains whether it is waiting for guests, approval or readiness.

The rounded rectangular felt table shows public seats, current turn, closed pile and face-up
discard. Tap **Draw closed** or an eligible **Pick discard** on your turn. Wild
discards are visibly locked under this prototype's house rules. Only your own
hand is face up. Matches open in landscape on phones that support app-controlled
rotation, with the table and hand beside each other. Leaving the match restores the
usual app orientation. The complete classic deck is bundled in the APK. Select a card to assign groups or
discard; declaring still requires the validated 13-card grouping. The server
controls the 60-second whole-turn timer and scores a timeout as a 40-point drop.

Android Studio's `OnlineOvalTablePreview` in `DesignPreviews.kt` shows native
portrait/landscape table and card previews without connecting to a game service.
Preview fixtures are never inserted into a user's database.

## Protocol

All responses use `Cache-Control: no-store`. Authenticated endpoints require `Authorization: Bearer <private token>`.

| Endpoint | Request / behavior |
| --- | --- |
| GET /health | Service/protocol availability |
| POST /v1/sessions | `{name}` → private token and player identity |
| POST /v1/rooms | `{requestId}` → create/recover the same lobby, with `ackRequestId` (legacy `{}` remains accepted) |
| POST /v1/rooms/CODE/join | `{}` → request a seat or resume existing seat |
| GET /v1/rooms/CODE?after=VERSION&wait=20 | Authorized snapshot / long poll |
| POST /v1/rooms/CODE/actions | `{version,requestId,action}` → validated mutation and matching `ackRequestId` |

Action types: `approve`, `remove`, `ready`, `start`, `leave`, `close`, `draw`, `discard`, `declare`, `drop`. Draw has source `closed` or `open`; discard/declaration has `cardId`; declaration additionally includes `groups: [[physicalCardId,...],...]`. Never add an endpoint that accepts arbitrary client-supplied hands/decks.

## Verification on 2026-12-05

The server test suite passed **13 tests**, covering rules, card conservation, valid/invalid declarations, scoring, deck recycling, turn enforcement, six-client room orchestration, hidden-card filtering, idempotent/stale actions, long polling, authenticated seat recovery across a database restart, result persistence and creator-only lobby closure.

Android debug and benchmark instrumentation APKs compiled. The existing **20 JVM tests** passed (17 domain/history and 3 ViewModel; unchanged tasks can be up-to-date). Debug lint completed with **0 errors and 9 warnings** after fixing the debug network configuration. The isolated scorekeeper `GameFlowTest` suite passed **9 tests in 139.569 seconds**, covering existing creation, scoring, Pool elimination, corrections/completion, history and themes. The final card-readability/accessibility build and lint passed in **2 minutes 21 seconds**.

An actual emulator client created a guest session, created room TMLERW, approved a fictional HTTP peer, marked ready and started a round. The peer drew/discarded through the normal API. Android then displayed its private 13-card hand, drew to 14, assigned a card to Group 1 and discarded back to 13. The peer dropped through the normal API; Android displayed TestPlayer winning with 0 points and SamplePeer receiving 40. This was one Android emulator plus one scripted HTTP peer, not two physical phones. No test-only dealing/backdoor endpoint was used. OS-level System UI/process ANR dialogs delayed initial attempts; a normal graphics restart allowed the flow to complete. Temporary display overrides were reset.

After restarting the server and reinstalling the final debug APK without clearing data, Android recovered the same guest identity, room TMLERW, private 13-card hand and 0/40 result. Return to rooms retained the Resume code. Creating and closing a fresh lobby through the confirmation returned to the room menu; closing notification was received through long polling. Original display settings were restored: 1280 × 2856 pixels, density 480. `docs/screenshots/online-table.png` captures the earlier functional table before compact group markers were refined; the final UI uses G1–G4/ungrouped dash markers with full accessibility descriptions. Six physical phones, all Android screen sizes and real internet play are not yet accepted.

## Deployment and privacy (steps 12–14)

The security and operations additions are described in [deployment instructions](online-deployment.md)
and [online privacy](online-privacy.md). They include bounded request/session limits,
concurrent long-poll limits, an explicitly trusted loopback TLS proxy, hourly retention,
database/scheduler health checks and a verified online SQLite backup/restore tool.
Linux systemd/Caddy service and backup-timer templates are prepared; no live host is configured.
See [current verification and release gates](online-verification.md) for the 34 server,
24 JVM and 17 emulator checks and the remaining real-network/device acceptance.

## Remaining before public play

Cross-device account/session recovery, actual HTTPS hosting, deployment of off-host backup rotation/alerts and six real-phone internet testing remain. Step 11's default timeout/restart policy is implemented; it still needs product acceptance under real phone networks. The bounded rate/poll controls are staging safeguards, not a completed independent security audit or DDoS defense. Use only the documented trusted-loopback proxy topology. The prototype is a single process with synchronous SQLite and bounded rooms; do not run independent replicas against one file.

Also resolve the previously reported application-ID registration/signing-key conflict before public distribution. Use the original owner signing key for updates. The existing stable signed 1.1.0 APK is not the new online development build.
