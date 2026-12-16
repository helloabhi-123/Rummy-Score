# RummyScore

Native Android Rummy scoreboard with a green-and-gold Compose design, local Room storage and light/dark/system themes.

The current gameplay Preview is **1.3.0-preview.8** (versionCode 15). Use
**Change game** from the practice table to return to practice, play with friends, or
open the scorekeeper. Practice results adapt to portrait and landscape. The center
cards have larger ranks and suits for easier reading. Drag cards
sideways to arrange your hand. In Points Rummy, drag a pile card into your hand,
or drag a hand card to the open pile or **Show hand**. Tap the cards you want to
combine, then tap **Group** at the lower right. Group labels show points and the
table shows the penalty for your current arrangement.
See the [implementation, verification and APK report](docs/premium-gameplay-report.md)
for screenshots and remaining real-device/production-release checks.

The `feature/online-rummy` development branch adds playable Classic Rummy and 13-card Points Rummy for 2–6 players through private rooms. It includes an authenticated Node/SQLite game server and Android lobby/table screens. See [online rules, setup, protocol and limits](docs/online-rummy.md). Online play needs a running server; no public hosting is configured. Existing offline scorekeeper games are not uploaded.

## Open and preview

Online operations: [staging deployment and backup/restore](docs/online-deployment.md),
[online privacy and retention](docs/online-privacy.md).

1. Install Android Studio and Android SDK Platform 35. Use JDK 17 for Gradle.
2. Open this repository's root directory and allow Gradle sync to finish.
3. Run the `app` configuration on an Android 8.0+ emulator or phone.
4. For visual review, open `app/src/main/java/com/rummyscore/app/ui/preview/DesignPreviews.kt` and select Android Studio's Split or Design view. It includes dark dashboard, light game setup and six-player scoreboard previews.

Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and Compose BOM 2024.12.01 are pinned in the project. The Compose compiler plugin uses the same Kotlin version. AGP/Gradle/JDK compatibility follows [Android's release documentation](https://developer.android.com/build/releases/agp-8-7-0-release-notes); Compose configuration follows the [official setup guide](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler).

## Build

Android Studio creates an ignored `local.properties` file pointing to your SDK. Alternatively set `ANDROID_HOME` to the installed SDK location.

```powershell
.\gradlew.bat :domain:test
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. After building, install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

The official Gradle wrapper is included. If it needs restoration, `node scripts/setup-wrapper.cjs` downloads the original wrapper files from the Gradle 8.9 repository.

## Local storage and backups

- Room stores the live database at `databases/rummyscore.db` under the application's private data directory. SQLite may create `-wal` and `-shm` files beside it while the database is open.
- Appearance preferences are stored separately in `files/datastore/rummyscore_settings.preferences_pb` under the same private directory.
- `data/schemas/com.rummyscore.data.RummyScoreDatabase/` contains exported Room schema descriptions for development and migration tests. These JSON files contain table definitions and metadata.
- Each installation keeps its own history. Uninstalling or clearing app storage removes that installation’s database and preferences. Android backup is disabled, including explicit exclusions for Android 12+ cloud backup and device transfer. Production, debug, and isolated benchmark installs have separate storage when their application IDs differ.
- Keep live database files and exports containing real player data out of source control.

To inspect development data, run the **debug** variant on an Android 8.1+ device or emulator, then open **View → Tool Windows → App Inspection → Database Inspector**. Select the running `com.rummyscore.app` process, open a saved game to initialize Room, and select `rummyscore.db`. Use sample data for shared screenshots and reports.

### Export and restore a game

Open a saved game and tap **Export game backup** (the save/download icon beside its title). Confirm **Choose location**, choose a folder in Android's file picker, and tap **Save**. Canceling the picker cancels export. The app confirms a successful write with **Game backup exported.**

Each file contains one game's players, colors, scoring rules, rounds, totals' source scores, creation time and completion status. Export games individually. Backups are plain JSON and include player names and scores, so choose a trusted location. Saving locally keeps the file on your phone; selecting another document provider saves it to that selected provider. The app requests no broad storage permission and does not upload files automatically.

Open **Settings → Import game backup**, pick a version-1 RummyScore JSON file, and confirm **Import copy**. Rounds and scores are validated together against the included rules. The app adds the result as a separate game with new internal IDs. A failed import leaves saved games intact.

Backups have a 4 MiB size limit and support up to 20,000 rounds per game. Older version-1 backups without the optional `playerColors` array remain supported and receive default player colors. Keep exported backup files separately from app-private storage if you want to retain them after uninstalling the app.

This example contains fictional players and one Points round. Score keys and the winner are zero-based positions in the players array. `createdAt` is Unix time in milliseconds.

```json
{"format":"rummyscore-game","version":1,"name":"Sample game","gameFormat":"POINTS","maxScore":80,"createdAt":1796256000000,"completed":false,"players":["Sample A","Sample B"],"rounds":[{"winner":0,"scores":{"0":0,"1":20}}],"customPoolLimit":null,"rulesVersion":1}
```

See [Android backup and device-transfer rules](https://developer.android.com/identity/data/autobackup) for how Android interprets the app's explicit exclusions.

## Release builds

Without owner credentials, `./gradlew.bat :app:assembleRelease` produces `app/build/outputs/apk/release/app-release-unsigned.apk`. For an owner-signed release, use Android Studio's **Build → Generate Signed Bundle / APK** wizard or the optional ignored local signing configuration. See [release signing and final device checks](docs/release-signing.md) for exact steps. The command-line `-PrequireReleaseSigning=true` flag requires owner configuration and prevents accidentally treating an unsigned build as a signed release. The benchmark APK uses an isolated package and the debug signing key for local testing.

## Current modules

```text
app/       Compose screens, reusable controls, previews, navigation and ViewModel
domain/    Android-independent models, scoring, validation, repository contracts and tests
data/      Room entities/DAO/repository and DataStore theme preferences
gradle/    Dependency catalog and Gradle wrapper
docs/      Implementation status
assets/    Branding handoff notes
scripts/   Wrapper bootstrap and optional local domain-test runner
```

See [implementation status](docs/implementation-status.md) for delivered features, limitations and verification. The [project plan](RummyScore-Plan.md) contains the larger roadmap. The status document records completed work and the checks still needed before distribution.
