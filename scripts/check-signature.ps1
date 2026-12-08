# Checks that a new Sortr APK is signed with the same key as the Sortr on your phone, so it
# installs as an update and keeps the vault and your progress (plan 6.1).
# Usage (from the project folder, phone connected by USB):
#   . .\scripts\env.ps1
#   .\scripts\check-signature.ps1                       # checks the arm64 release APK
#   .\scripts\check-signature.ps1 path\to\other.apk

param(
    [string]$Apk = "app\build\outputs\apk\release\app-arm64-v8a-release.apk"
)

$ErrorActionPreference = "Stop"
$apksigner = Get-ChildItem "$env:ANDROID_HOME\build-tools" -Directory |
    Sort-Object Name | Select-Object -Last 1 | ForEach-Object { Join-Path $_.FullName "apksigner.bat" }

function Get-Fingerprint([string]$path) {
    $line = & $apksigner verify --print-certs $path | Select-String "Signer #1 certificate SHA-256 digest"
    if (-not $line) { throw "Couldn't read the signature of $path" }
    return ($line.ToString() -split ":\s*", 2)[1].Trim()
}

if (-not (Test-Path $Apk)) { throw "No APK at $Apk. Build it first: gradle :app:assembleRelease" }
$new = Get-Fingerprint $Apk
Write-Host "New APK:      $new"

$installed = (& adb shell pm path com.sortr.app) -split "`n" | Where-Object { $_ -like "package:*base.apk" } |
    Select-Object -First 1
if (-not $installed) {
    Write-Host "Sortr isn't installed on the connected phone, so there's nothing to compare with."
    exit 1
}
$phoneCopy = Join-Path $env:TEMP "sortr-on-phone.apk"
& adb pull ($installed -replace "^package:", "").Trim() $phoneCopy | Out-Null
$phone = Get-Fingerprint $phoneCopy
Remove-Item $phoneCopy
Write-Host "On the phone: $phone"

if ($new -eq $phone) {
    Write-Host "Same key: the new APK installs over your current Sortr." -ForegroundColor Green
} else {
    Write-Host "Different key: don't install it, it can't update your current Sortr." -ForegroundColor Red
    exit 1
}
