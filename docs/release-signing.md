# RummyScore owner-signed release

Stable version: 1.1.0 (code 2). The online development branch is 1.2.0-dev (code 3) and requires a configured game service before online play can be distributed. Package: `com.rummyscore.app`. Rebuild with the original owner key for an update. Verify and test the exact owner-signed artifact for each version before distribution. An unsigned build is not a distributable APK.

## First release key in Android Studio

1. Choose **Build > Generate Signed Bundle / APK > APK** and select the app module.
2. If this is the first release and no owner key exists, select **Create new**. Save the keystore in a private directory outside this project. Choose your own strong passwords, alias and certificate identity in the wizard. Keep the key valid for the intended lifetime of the app. Do not send passwords in chat.
3. If a key already exists, select that keystore and its original alias instead. Use the same signing identity for future updates.
4. Choose the **release** variant and a private output directory, then build. Record the signed APK's actual output path.
5. Keep an independent private backup of the keystore, alias and passwords. Losing a self-distributed app's signing key prevents updates signed with that identity.

The debug installation uses another signing identity. Test the owner-signed APK on a clean emulator or a separate Android user. Do not uninstall a populated installation to resolve a signature mismatch: uninstalling deletes its local games. Export any games you need to retain first.

## Optional repeatable command-line signing

Copy `keystore.properties.example` to the ignored `keystore.properties` and fill it locally, or put the real properties file outside this repository and set `RUMMYSCORE_KEYSTORE_PROPERTIES` to its absolute path. Use forward slashes in Windows paths. The properties file stores passwords in plain text; restrict local access and keep it private.

```powershell
.\gradlew.bat :app:assembleRelease -PrequireReleaseSigning=true --max-workers=1
```

The flag stops configuration if the signing file is absent. Partial configuration also fails with the missing field name, without printing its value. Without owner configuration, ordinary `assembleRelease` intentionally produces an unsigned APK. The release never falls back to the debug key. The isolated `.benchmark` variant retains its own debug signing.

With the local owner configuration, the expected output is `app/build/outputs/apk/release/app-release.apk`. Preserve `app/build/outputs/mapping/release/mapping.txt` privately for this exact build.

## Verify the exact signed file

Use the installed SDK build-tools version (36.0.0 is available on this machine):

```powershell
$releaseApk = 'C:\YOUR_PRIVATE_OUTPUT\app-release.apk'
$buildTools = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
& "$buildTools\apksigner.bat" verify --verbose --print-certs $releaseApk
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }
& "$buildTools\zipalign.exe" -c -P 16 -v 4 $releaseApk
if ($LASTEXITCODE -ne 0) { throw 'APK alignment verification failed' }
Get-FileHash -Algorithm SHA256 -LiteralPath $releaseApk
```

Confirm the certificate belongs to the intended owner key, package/version are correct, and the release is not debuggable. Preserve the certificate fingerprint and SHA-256 checksum with the release record. Never publish the keystore, passwords, signing properties, local databases or private R8 mapping.

## Final device acceptance

Install the exact verified APK on a clean test device. Check first launch, icon/splash, both themes, two-/six-player creation, round save/correction/deletion, Pool 101/201 elimination, completion/reopening, export/import, and persistence after force-stop in airplane mode. Capture failures with Logcat. Verify an upgrade with the same owner key preserves saved games before publishing subsequent versions.

The Compose instrumentation suite runs against `.benchmark`; passing it does not replace testing the shrunk owner-signed release. Publish only the tested signed APK and its checksum on GitHub Releases. GitHub Pages can link to that release; it does not execute an Android APK.
