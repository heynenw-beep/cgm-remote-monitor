# Builds a test APK of IPTV Unlocked on the PC, from this folder (same way as MiGi / VinoFlow):
#
#   .\build-apk.ps1            (fetches the latest code of the branch first, then builds)
#   .\build-apk.ps1 -NoPull    (builds the code as it is)
#
# Each build goes to %USERPROFILE%\IPTVUnlocked-apk\iptv-unlocked-vN.apk, N one more than the last one (never
# overwritten). Signed with keystore.properties when present, otherwise with this PC's debug key.
# Then: bash install-apk.sh   (installs it over Wi-Fi on the phone / TV)
param([switch]$NoPull)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $NoPull) {
    $branch = (git rev-parse --abbrev-ref HEAD).Trim()
    Write-Host "Updating the code ($branch)…"
    git pull --ff-only origin $branch
    if ($LASTEXITCODE -ne 0) { throw 'git pull failed (local changes?)' }
}

$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
if (-not (Test-Path local.properties)) {
    'sdk.dir=' + ($sdk -replace '\\', '/' -replace ':', '\:') | Set-Content -Encoding ascii local.properties
}

$out = Join-Path $env:USERPROFILE 'IPTVUnlocked-apk'
New-Item -ItemType Directory -Force $out | Out-Null
$n = 1 + (@(Get-ChildItem $out -Filter 'iptv-unlocked-v*.apk' | ForEach-Object { [int]($_.BaseName -replace '^iptv-unlocked-v', '') }) + 0 | Measure-Object -Maximum).Maximum
# Gradle writes its notes to stderr: not an error for PowerShell.
$ErrorActionPreference = 'Continue'
& .\gradlew.bat assembleRelease 2>&1 | Write-Host
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'build failed' }
$apk = Join-Path $out "iptv-unlocked-v$n.apk"
Copy-Item app\build\outputs\apk\release\app-release.apk $apk
Write-Host "Done: $apk"
Write-Host "Install it over Wi-Fi: bash install-apk.sh"
