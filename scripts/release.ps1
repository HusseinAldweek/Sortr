# Makes the Sortr release on this PC (plan 14.2), step by step, and stops at the first problem.
#
# Usage (from the project folder, with E: plugged in and the phone connected by USB):
#   . .\scripts\env.ps1
#   .\scripts\release.ps1
#
# What it does:
#   1. Checks the backed-up signing key named in local.properties is there.
#   2. Runs the tests, then builds the phone APKs signed with that key, the Windows installer and
#      the portable zip.
#   3. Checks the new APK is signed with the same key as the Sortr on your phone (skipped, with a
#      warning, if no phone is connected).
#   4. Copies the four files into release\<version>\.
#   5. Asks before publishing anything. With GitHub's gh tool it creates the GitHub release
#      v<version> from RELEASE_NOTES.md with the four files; without it, it opens GitHub's
#      new-release page and the folder so you can drag the files in.
#
# Installing on the phone (clean and update) stays a manual step: see TESTING.md.

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Step([string]$text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Stop-With([string]$text) { Write-Host $text -ForegroundColor Red; exit 1 }

$version = (Select-String -Path "gradle.properties" -Pattern "^sortr.versionName=(.+)$").Matches[0].Groups[1].Value.Trim()
Write-Host "Sortr $version"

Step "1. Signing key"
if (-not (Test-Path "local.properties")) { Stop-With "There's no local.properties, so the release would be signed with the debug key." }
$match = Select-String -Path "local.properties" -Pattern "^sortr.signing.storeFile=(.+)$"
if (-not $match) { Stop-With "local.properties doesn't name the signing key (sortr.signing.storeFile)." }
$keystore = $match.Matches[0].Groups[1].Value.Trim() -replace "\\\\", "\" -replace "\\:", ":"
if (-not (Test-Path $keystore)) { Stop-With "The signing key isn't at $keystore. Plug in the drive that holds it." }
Write-Host "Found $keystore"

Step "2. Tests and builds (this takes a while)"
& gradle test :desktop:check
if ($LASTEXITCODE -ne 0) { Stop-With "Some tests failed. Nothing was built." }
& gradle :app:assembleRelease :desktop:packageMsi :desktop:packagePortableZip
if ($LASTEXITCODE -ne 0) { Stop-With "The build failed." }

$files = @(
    "app\build\outputs\apk\release\app-arm64-v8a-release.apk",
    "app\build\outputs\apk\release\app-universal-release.apk",
    "desktop\build\compose\binaries\main\msi\Sortr-$version.msi",
    "desktop\build\compose\binaries\main\zip\Sortr-$version-portable.zip"
)
foreach ($file in $files) { if (-not (Test-Path $file)) { Stop-With "Missing after the build: $file" } }

Step "3. Same key as the Sortr on your phone"
$phones = (& adb devices) | Select-String "\tdevice$"
if ($phones) {
    & .\scripts\check-signature.ps1
    if ($LASTEXITCODE -ne 0) { Stop-With "Stopped: the new APK can't update the Sortr on your phone." }
} else {
    Write-Host "No phone connected, so this check was skipped. Run .\scripts\check-signature.ps1 before installing." -ForegroundColor Yellow
}

Step "4. Files"
$out = "release\$version"
New-Item -ItemType Directory -Force $out | Out-Null
foreach ($file in $files) { Copy-Item $file $out -Force }
Get-ChildItem $out | ForEach-Object { "{0,-34} {1,8:N1} MB" -f $_.Name, ($_.Length / 1MB) }

Step "5. GitHub release v$version"
$answer = Read-Host "Publish the GitHub release v$version now? Anyone can download it. (y/n)"
if ($answer -ne "y") {
    Write-Host "Not published. The files are in $out."
    exit 0
}
$assets = Get-ChildItem $out | ForEach-Object { $_.FullName }
if (Get-Command gh -ErrorAction SilentlyContinue) {
    & gh release create "v$version" @assets --title "Sortr $version" --notes-file RELEASE_NOTES.md
    if ($LASTEXITCODE -ne 0) { Stop-With "gh couldn't create the release. The files are in $out." }
    Write-Host "Published." -ForegroundColor Green
} else {
    Write-Host "GitHub's gh tool isn't installed, so do it on the website:"
    Write-Host "  tag v$version, title 'Sortr $version', paste RELEASE_NOTES.md, drag in the files from $out."
    Start-Process "https://github.com/HusseinAldweek/Sortr/releases/new?tag=v$version"
    Start-Process explorer.exe (Resolve-Path $out)
}
