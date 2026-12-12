param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [string]$PreviousApk,
    [string]$SdkPath = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$BuildToolsVersion = '36.0.0'
)
$ErrorActionPreference = 'Stop'
$toolsPath = Join-Path $SdkPath "build-tools\$BuildToolsVersion"
$signer = Join-Path $toolsPath 'apksigner.bat'
$aapt = Join-Path $toolsPath 'aapt.exe'

function Read-Release([string]$Path) {
    $resolved = (Resolve-Path -LiteralPath $Path).Path
    $verification = & $signer verify --print-certs $resolved 2>&1
    if ($LASTEXITCODE -ne 0) { throw "APK signature verification failed for $resolved" }
    if ($verification | Select-String '^Signer #1 certificate DN:.*CN=Android Debug') {
        throw 'The APK uses the Android debug signing key. Build with the existing owner release key.'
    }
    $certificate = $verification | Select-String '^Signer #1 certificate SHA-256 digest: (.+)$'
    if (!$certificate) { throw 'APK signing certificate was unavailable.' }
    $badging = & $aapt dump badging $resolved 2>&1
    if ($LASTEXITCODE -ne 0) { throw "Could not read package metadata for $resolved" }
    $package = $badging | Select-String "^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'"
    if (!$package) { throw 'APK package metadata was unavailable.' }
    [PSCustomObject]@{
        Path = $resolved
        Package = $package.Matches[0].Groups[1].Value
        VersionCode = [long]$package.Matches[0].Groups[2].Value
        VersionName = $package.Matches[0].Groups[3].Value
        Certificate = $certificate.Matches[0].Groups[1].Value
    }
}

$current = Read-Release $Apk
if ($current.Package -ne 'com.rummyscore.app') { throw 'Expected the RummyScore release package.' }
if ($PreviousApk) {
    $previous = Read-Release $PreviousApk
    if ($previous.Package -ne $current.Package) { throw 'The APK package names differ.' }
    if ($previous.Certificate -ne $current.Certificate) { throw 'The APK signing certificates differ.' }
    if ($current.VersionCode -le $previous.VersionCode) { throw 'The new versionCode must exceed the previous release.' }
    Write-Output 'Package, certificate and upgrade version checks passed.'
}
$current | Select-Object Package, VersionCode, VersionName
Write-Output 'APK signature verification passed. Installation and saved-data checks require a connected test device.'
