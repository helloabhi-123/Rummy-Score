# Device and release checks

## Local preparation

Use JDK 21 and Android SDK Build Tools 36.0.0 for the commands below.
Build the current app with Android Studio or `./gradlew.bat :app:assembleDebug`.
Create the signed release with the existing owner key through Android Studio.
The current application has versionCode 13. The previous signed 1.1.0 APK has versionCode 2.

Verify both APKs before testing an upgrade.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/verify-release.ps1 -Apk app/release/app-release.apk
powershell -ExecutionPolicy Bypass -File scripts/verify-release.ps1 -Apk PATH-TO-NEW-SIGNED-APK -PreviousApk PATH-TO-PREVIOUS-SIGNED-APK
```

Keep a separate copy of the previous signed APK before building the replacement.
The script rejects invalid signatures, different signing certificates, different packages,
and a versionCode that does not increase.

## Redmi installation and saved-data upgrade

1. Back up existing scorekeeper games using the app export action. Record the practice
   balance and an unfinished hand. Use a test phone or Android user profile for fresh installs.
2. Enable USB debugging, connect the phone, accept its debugging prompt, and check
   `adb devices -l`. Select its serial explicitly when multiple devices are attached.
3. With the previous owner-signed version installed, create a sample scorekeeper game
   with a saved round. Record player names, scores and theme.
4. Install the verified newer owner-signed APK with
   `adb -s PHONE-SERIAL install -r PATH-TO-NEW-SIGNED-APK`.
5. Open the app and compare saved players, rounds, scores and theme. Versions that already
   support practice must retain the recorded practice balance and unfinished hand.
   Version 1.1.0 gains a new practice wallet starting at 1,000 demo coins.
6. Force-stop and reopen. Check the same data again. Export and import a sample game.
7. In airplane mode, start or resume practice, draw, discard, wait for the computer,
   finish the round, and verify the balance changes once.
8. Scroll a history containing many games and inspect text at normal and enlarged font sizes.
   Record frame timing on the phone using the existing GameFlowTest workload in the
   isolated benchmark package. Emulator timing measures the emulator environment.
   Seeded instrumentation tests clear benchmark test data. Run them in a dedicated
   Android user profile or emulator when using the RummyScore Preview package.

If an upgrade fails, retain the installed app and its data while diagnosing the
package version and signing certificate.

## Public multiplayer

Deploy the prepared service using [online-deployment.md](online-deployment.md).
Run `node server/scripts/healthcheck.mjs https://YOUR-DOMAIN`, then build the
signed APK with `-PrummyServerUrl=https://YOUR-DOMAIN`.

Use two phones on different internet connections first, then repeat with three,
four, five and six players. For each count, verify room creation, join approval,
ready state, start, each player's draw/discard turn, private hands, declaration,
result and rejoin. Disconnect a player, restart the app, retry an action and confirm
that a repeated request produces one action. Repeat for both supported online rule sets.

Record the APK version, server revision, phone models, Android versions and results.
Local HTTP simulations and emulator checks do not establish public internet or
physical-device results.
