# RummyScore — Android Project Plan

Status: Initial Android design implemented. See README.md and docs/implementation-status.md for the current scope, verification and remaining work.

## 1. App identity

- App name: **RummyScore**
- Official logo: the green-and-gold RummyScore artwork supplied by the user in this conversation (crown, four aces, RummyScore lettering, tagline, chips and point-table clipboard).
- Tagline: **Play Smart. Track Every Point.**
- Platform: Native Android, offline-first.
- Proposed application ID: `com.rummyscore.app` (confirm ownership before publishing).
- Initial version: `1.0.0`, version code `1`.
- Minimum Android version: Android 8.0, API 26.
- Testing APK: `RummyScore-debug.apk` when copied for distribution.
- Release APK: `RummyScore-1.0.0.apk` when copied for distribution.
- Gradle's default debug output: `app/build/outputs/apk/debug/app-debug.apk`.

This application records scores only. It does not support betting, deposits, withdrawals, or cash prizes.

### Approved logo and asset plan

Use the supplied artwork as the app's branding reference. Preserve its green-and-gold palette, lettering and visual identity rather than substituting a new logo.

Planned asset locations:

- `assets/branding/rummyscore-logo-original.png`: unchanged source artwork, once available as a local file.
- `app/src/main/res/drawable-nodpi/rummyscore_logo.webp`: full artwork for the home/about branding, scaled proportionally without stretching.
- `app/src/main/res/drawable/ic_rummyscore_foreground.xml` or a density-appropriate raster foreground: launcher/splash asset adapted from the approved artwork.
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`: adaptive launcher definitions with a green background and a foreground kept within Android's icon safe area.
- Density-specific launcher resources in `mipmap-mdpi` through `mipmap-xxxhdpi` as needed.

The full image includes fine lettering and a tagline that become difficult to read at launcher sizes. Preserve the original for larger displays; prepare a legible launcher/splash adaptation using its central card-and-crown motif during implementation. Preview circular, rounded-square and other launcher masks before finalizing. Android's splash icon uses the compact adaptation; show the full logo and readable tagline within the app where space permits.

The logo is currently visible in the conversation but was not found as a local image attachment. No source image has been copied or icon resources generated yet. Keep those steps pending until the original image file is accessible during implementation.

## 2. Technology and architecture

Use Kotlin, Jetpack Compose with Material 3, Navigation Compose, ViewModel, StateFlow, Room, Preferences DataStore, and Gradle Kotlin DSL. Select mutually compatible stable dependency versions during initialization and record them in the version catalog.

Use a small multi-module structure with three modules:

| Module | Responsibility | Dependencies |
| --- | --- | --- |
| `:app` | Compose UI, ViewModels, navigation, application wiring, Android sharing and feedback | `:domain`, `:data` |
| `:domain` | Pure Kotlin models, repository interfaces, scoring rules, validation, use cases | No Android or database dependencies |
| `:data` | Room persistence, repository implementations, DataStore settings | `:domain` |

Feature folders in `:app` keep related screens together without introducing a separate Gradle module for every screen. Start with explicit constructor injection and a small application container; ViewModels receive dependencies through a factory. Avoid adding an injection framework unless the application grows enough to justify it.

Data flow: Compose screen → ViewModel → domain use case/repository interface → data repository → Room or DataStore. Saved data flows back through observable streams into immutable UI state.

## 3. Proposed file structure

This tree describes files to create during implementation. Generated build output, local SDK paths, signing credentials, and IDE caches are excluded from source control.

```text
Rummy-Score/
├── RummyScore-Plan.md
├── README.md
├── .gitignore
├── .editorconfig
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── docs/
│   ├── architecture.md
│   ├── scoring-rules.md
│   ├── database-schema.md
│   ├── ui-guidelines.md
│   ├── testing.md
│   └── build-and-release.md
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/rummyscore/app/
│       │   │   ├── RummyScoreApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── di/
│       │   │   │   ├── AppContainer.kt
│       │   │   │   └── RummyScoreViewModelFactory.kt
│       │   │   ├── navigation/
│       │   │   │   ├── AppDestination.kt
│       │   │   │   ├── RummyScoreNavHost.kt
│       │   │   │   └── MainNavigation.kt
│       │   │   ├── ui/
│       │   │   │   ├── RummyScoreApp.kt
│       │   │   │   ├── theme/
│       │   │   │   │   ├── Color.kt
│       │   │   │   │   ├── Theme.kt
│       │   │   │   │   ├── Type.kt
│       │   │   │   │   ├── Shape.kt
│       │   │   │   │   └── Spacing.kt
│       │   │   │   ├── adaptive/
│       │   │   │   │   └── AdaptiveGameLayout.kt
│       │   │   │   └── components/
│       │   │   │       ├── PrimaryButton.kt
│       │   │   │       ├── SecondaryButton.kt
│       │   │   │       ├── PlayerCard.kt
│       │   │   │       ├── ScoreCard.kt
│       │   │   │       ├── PointTable.kt
│       │   │   │       ├── PlayerAvatar.kt
│       │   │   │       ├── GameHistoryCard.kt
│       │   │   │       ├── WinnerCard.kt
│       │   │   │       ├── EmptyState.kt
│       │   │   │       ├── LoadingState.kt
│       │   │   │       ├── ConfirmationDialog.kt
│       │   │   │       ├── CustomTopBar.kt
│       │   │   │       └── BottomNavigationBar.kt
│       │   │   ├── feature/
│       │   │   │   ├── home/
│       │   │   │   │   ├── HomeScreen.kt
│       │   │   │   │   ├── HomeViewModel.kt
│       │   │   │   │   └── HomeUiState.kt
│       │   │   │   ├── creategame/
│       │   │   │   │   ├── CreateGameScreen.kt
│       │   │   │   │   ├── CreateGameViewModel.kt
│       │   │   │   │   ├── CreateGameUiState.kt
│       │   │   │   │   ├── PlayerEditor.kt
│       │   │   │   │   └── ScoringRulesEditor.kt
│       │   │   │   ├── pointtable/
│       │   │   │   │   ├── PointTableScreen.kt
│       │   │   │   │   ├── PointTableViewModel.kt
│       │   │   │   │   └── PointTableUiState.kt
│       │   │   │   ├── roundentry/
│       │   │   │   │   ├── RoundEntryDialog.kt
│       │   │   │   │   ├── RoundEntryViewModel.kt
│       │   │   │   │   ├── RoundEntryUiState.kt
│       │   │   │   │   └── CardScoreInput.kt
│       │   │   │   ├── summary/
│       │   │   │   │   ├── GameSummaryScreen.kt
│       │   │   │   │   ├── GameSummaryViewModel.kt
│       │   │   │   │   └── GameSummaryUiState.kt
│       │   │   │   ├── history/
│       │   │   │   │   ├── HistoryScreen.kt
│       │   │   │   │   ├── HistoryViewModel.kt
│       │   │   │   │   └── HistoryUiState.kt
│       │   │   │   └── settings/
│       │   │   │       ├── SettingsScreen.kt
│       │   │   │       ├── SettingsViewModel.kt
│       │   │   │       ├── SettingsUiState.kt
│       │   │   │       └── AboutScreen.kt
│       │   │   └── platform/
│       │   │       ├── GameSummarySharer.kt
│       │   │       └── FeedbackController.kt
│       │   └── res/
│       │       ├── drawable/
│       │       │   └── ic_rummyscore_foreground.xml
│       │       ├── mipmap-anydpi-v26/
│       │       │   ├── ic_launcher.xml
│       │       │   └── ic_launcher_round.xml
│       │       ├── values/
│       │       │   ├── strings.xml
│       │       │   ├── colors.xml
│       │       │   └── themes.xml
│       │       └── values-night/
│       │           └── themes.xml
│       ├── test/java/com/rummyscore/app/
│       │   └── feature/
│       │       ├── CreateGameViewModelTest.kt
│       │       ├── RoundEntryViewModelTest.kt
│       │       └── PointTableViewModelTest.kt
│       └── androidTest/java/com/rummyscore/app/
│           ├── GameFlowTest.kt
│           ├── HistoryFlowTest.kt
│           └── AdaptiveLayoutTest.kt
├── domain/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/kotlin/com/rummyscore/domain/
│       │   ├── model/
│       │   │   ├── Game.kt
│       │   │   ├── GameFormat.kt
│       │   │   ├── GameStatus.kt
│       │   │   ├── Player.kt
│       │   │   ├── PlayerStatus.kt
│       │   │   ├── Round.kt
│       │   │   ├── Score.kt
│       │   │   ├── Card.kt
│       │   │   ├── ScoringRules.kt
│       │   │   ├── GameStanding.kt
│       │   │   └── AppSettings.kt
│       │   ├── repository/
│       │   │   ├── GameRepository.kt
│       │   │   └── SettingsRepository.kt
│       │   ├── scoring/
│       │   │   ├── ScoringEngine.kt
│       │   │   ├── CardPointCalculator.kt
│       │   │   ├── PointsScoringPolicy.kt
│       │   │   ├── PoolScoringPolicy.kt
│       │   │   ├── CustomScoringPolicy.kt
│       │   │   └── StandingsCalculator.kt
│       │   ├── validation/
│       │   │   ├── GameValidator.kt
│       │   │   ├── RoundValidator.kt
│       │   │   └── ValidationResult.kt
│       │   └── usecase/
│       │       ├── CreateGameUseCase.kt
│       │       ├── ObserveGameUseCase.kt
│       │       ├── SaveRoundUseCase.kt
│       │       ├── DeleteRoundUseCase.kt
│       │       ├── CompleteGameUseCase.kt
│       │       ├── ReopenGameUseCase.kt
│       │       └── ObserveGameHistoryUseCase.kt
│       └── test/kotlin/com/rummyscore/domain/
│           ├── scoring/
│           │   ├── CardPointCalculatorTest.kt
│           │   ├── PointsScoringPolicyTest.kt
│           │   ├── PoolScoringPolicyTest.kt
│           │   ├── CustomScoringPolicyTest.kt
│           │   └── StandingsCalculatorTest.kt
│           ├── validation/
│           │   ├── GameValidatorTest.kt
│           │   └── RoundValidatorTest.kt
│           └── usecase/
│               └── SaveRoundUseCaseTest.kt
└── data/
    ├── build.gradle.kts
    ├── schemas/                         # Committed Room schema exports
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   └── java/com/rummyscore/data/
        │       ├── local/
        │       │   ├── RummyScoreDatabase.kt
        │       │   ├── entity/
        │       │   │   ├── GameEntity.kt
        │       │   │   ├── PlayerEntity.kt
        │       │   │   ├── RoundEntity.kt
        │       │   │   ├── ScoreEntity.kt
        │       │   │   └── GameRulesEntity.kt
        │       │   ├── dao/
        │       │   │   └── GameDao.kt
        │       │   ├── relation/
        │       │   │   ├── GameWithPlayersAndRounds.kt
        │       │   │   └── RoundWithScores.kt
        │       │   ├── converter/
        │       │   │   └── DatabaseConverters.kt
        │       │   └── migration/
        │       │       └── DatabaseMigrations.kt
        │       ├── preferences/
        │       │   ├── SettingsDataStore.kt
        │       │   └── PreferenceKeys.kt
        │       ├── mapper/
        │       │   └── GameMappers.kt
        │       └── repository/
        │           ├── RoomGameRepository.kt
        │           └── DataStoreSettingsRepository.kt
        ├── test/java/com/rummyscore/data/
        │   └── mapper/
        │       └── GameMappersTest.kt
        └── androidTest/java/com/rummyscore/data/
            ├── GameDaoTest.kt
            ├── RoundTransactionTest.kt
            ├── DatabaseMigrationTest.kt
            └── SettingsPersistenceTest.kt
```

Use Android's splash-screen API with the app icon and theme rather than adding an artificial loading screen. Display the tagline on the home screen if splash API constraints prevent rendering it appropriately. Add bundled fonts and sound assets only when licensed assets are selected; neither should require network access.

## 4. Feature requirements

| Area | Planned behavior |
| --- | --- |
| Home | Create game, resume unfinished games, recent games, completed-game count, history and settings access |
| Game creation | Game name, format, 2–6 players, editable names, initials/colors, configurable scoring rules |
| Player management | Add, rename and remove players before starting; reject blank and duplicate names after trimming and case normalization |
| Point table | Dynamic player columns, all saved rounds, current-round indicator, cumulative totals, player status and readable horizontal scrolling |
| Compact layout | Player-card view with round details so six players remain readable on small phones |
| Round entry | Manual scores, optional card-value calculation, explicit round winner selection, validation, review and confirmation |
| Round changes | Edit/delete rounds, recalculate totals and replay elimination decisions for subsequent rounds |
| Summary | Rankings, winner when confirmed under selected rules, round count, player totals, native text sharing and new-game action |
| History | Completed and unfinished games, name search, date filter, details, resume and confirmed deletion |
| Settings | System/light/dark theme, default player count and format, sound/haptic toggles, confirmed history clearing, about/version |

All saved rounds persist immediately. A summary Save action should clearly confirm persistence or complete the game; it must not imply that previously entered rounds are unsaved. Destructive actions require confirmation. A completed game requires an explicit reopen confirmation before editing.

## 5. Scoring decisions to review

These are proposed defaults, not a claim that every Rummy group uses the same rules. Record the selected rules with each game so later settings changes cannot change past results.

- Formats: Points, Pool 101, Pool 201, and Custom.
- Manual entry accepts nonnegative whole-number points within the game's configured maximum.
- Card calculator defaults: Ace/King/Queen/Jack = 10, number cards = face value, joker = 0; allow configurable values and a per-round cap.
- Card-value calculation totals the penalty cards entered by the user. Automatic hand validation, meld detection, and declaration checking are outside the initial scope.
- A round winner is explicitly selected and confirmed. Apply the game's winner-score rule, initially zero.
- Points mode records cumulative penalties; completing the game requires user confirmation. Proposed ranking is lowest total first, with tied positions preserved.
- Pool presets propose elimination at totals greater than or equal to 101 or 201 respectively. The threshold and comparison must be visible in the rules editor.
- Eliminated players receive no new scores in later rounds. Do not manufacture zero-score entries for their absence.
- Pool final standings must account for elimination order and active status, rather than simply sorting totals. Propose latest elimination first among eliminated players, tied elimination round resolved by lower total, with remaining ties preserved.
- If one eligible player remains, show that player as a winner candidate and request confirmation before completing the game.
- Custom mode configures supported parameters such as card values, score cap, pool threshold, winner score and ranking direction. Arbitrary executable formulas are outside the initial scope.
- Editing an earlier round replays later eligibility. If existing later scores become invalid, reject the change with a clear explanation until the conflicting later rounds are corrected or removed. Never silently discard scores.
- Drop penalties, re-entry, split prizes and group-specific tie-breakers need explicit specification before being added. No monetary calculation is included.

## 6. Persistence and integrity

- `GameEntity`: identity, name, format, timestamps and lifecycle status.
- `PlayerEntity`: game foreign key, name, avatar color and stable display order.
- `RoundEntity`: game foreign key, round number and timestamp; unique `(gameId, roundNumber)`.
- `ScoreEntity`: round/player references, points and explicit winner marker; unique `(roundId, playerId)`.
- `GameRulesEntity`: one immutable rule snapshot per game, including a rule schema version.
- Saved score rows are the source of truth. Derive player totals, standings, elimination state, player count and next round from persisted data instead of maintaining independently editable copies.
- Use foreign keys, indexes and transactions. Validate that each score's round and player belong to the same game; foreign keys to separate tables alone do not guarantee this.
- Save all entries for a round atomically, enforce expected eligible players, and guard against double submission.
- Observe a consistent game snapshot with Room relations/transactions before calculating standings.
- Preserve history across settings changes, app restarts and database upgrades. Export schemas and add tested migrations; do not use destructive migration fallback for user data.
- Persist unfinished game setup and round-entry drafts through saved state where practical; committed rounds must survive process death. Clearly distinguish an unsaved draft from a saved round.

## 7. Visual design and accessibility

Dark palette: background `#101A17`, secondary background `#192923`, card `#22372F`, green `#16A36A`, gold `#E5B85C`, primary text `#FFFFFF`, secondary text `#A9B8B0`, warning `#E45D5D`.

Create a matching accessible light palette. Use Manrope/Inter or licensed equivalents bundled locally, bold tabular score numbers, rounded cards, consistent spacing, and restrained motion. Verify text contrast instead of assuming every palette combination passes.

Adapt to available window width: bottom navigation on compact windows and a navigation rail where appropriate on larger windows. Support portrait, landscape, font scaling, touch targets of at least 48 dp, edge-to-edge insets, screen-reader labels, keyboard visibility, loading/empty/error states, and status labels that do not rely on color alone.

## 8. Implementation phases

1. **Architecture and initialization:** Initialize the three modules, Gradle wrapper/version catalog, manifest, SDK configuration, app identity and build documentation. Verify a baseline build.
2. **Theme and navigation:** Add themes, splash integration, app navigation, reusable controls and adaptive scaffolding. Verify launch and navigation.
3. **Home and game creation:** Implement dashboard and game setup against domain interfaces. Validate input and lifecycle state.
4. **Player management:** Implement names, colors, player count and pre-game edits. Test player validation.
5. **Point table:** Build table/card layouts and round presentation. Verify 2-player and 6-player layouts.
6. **Scoring and validation:** Implement format policies, card scoring, round entry, totals, standings, edits and eligibility replay. Run scoring unit tests.
7. **Room integration:** Implement entities, relations, rule snapshots, repositories, transactional round writes and restart recovery. Replace any temporary in-memory wiring. Test persistence and constraints.
8. **Summary and history:** Implement completion/reopen behavior, search/date filters, delete confirmations and native sharing. Verify complete-game and resume flows.
9. **Settings and adaptive polish:** Integrate DataStore, feedback controls, accessibility and small-phone/tablet layouts. Verify settings do not alter game history.
10. **Validation and APK:** Run unit/instrumentation tests, lint and builds, correct failures, generate a debug APK and document secure release signing.

For every phase, report changes and affected files, run relevant checks, and fix errors before continuing. Early phases may use an in-memory repository to exercise screens; do not present that as durable storage or as the completed application.

## 9. Acceptance checks

- Create valid games with both 2 and 6 players; reject invalid names and counts.
- Save rounds with different scores; verify totals agree across dashboard, table and summary.
- Verify all formats, custom rules, caps, invalid input, winners, ties and pool threshold boundaries.
- Edit/delete prior rounds and verify recalculation plus elimination consistency.
- Confirm double taps cannot create duplicate rounds and failed writes cannot partially save one.
- Complete a game, confirm reopen before modification and share its summary.
- Search/filter history, resume unfinished games and confirm destructive operations.
- Close/restart the app, simulate process recreation, and verify persisted history and active games.
- Verify full operation offline and without an unnecessary internet permission.
- Exercise light/dark/system themes, large fonts, landscape, small phones, tablets and six-player tables.
- Verify settings persist, migrations preserve games and clear-history does not reset unrelated preferences.
- Build and install the debug APK on an emulator or device; report any unavailable SDK/device checks honestly.

## 10. Build and release documentation to deliver

After implementation, provide Android Studio setup instructions, selected JDK/SDK requirements, exact build commands, test results, APK paths and device installation instructions.

Expected Windows debug build command: `./gradlew.bat :app:assembleDebug`.

Expected debug APK path: `app/build/outputs/apk/debug/app-debug.apk`.

Configure release signing through local environment values or an ignored local properties file. Keep keystores, passwords, `local.properties` and generated APKs out of source control. A signed release requires the owner's signing credentials; document the configuration without inventing or exposing secrets.

## 11. Current review checkpoint

The user approved starting the design implementation. The three-module Android project and initial Compose screens now exist. The tree above remains the target architecture; small related types currently share files rather than creating empty placeholder files. See docs/implementation-status.md for the delivered design scope and work still pending.
