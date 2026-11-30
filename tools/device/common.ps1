# Shared setup for the device scripts (dot-sourced): JDK, local.properties, adb. Sets $Repo, $Adb, $Pkg, $DeviceDir.
. (Join-Path $PSScriptRoot "..\golden\common.ps1")
$Pkg = "com.joshuamootoo.uprzx"
$DeviceDir = "/sdcard/Android/data/$Pkg/files"
$Sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
if ($env:ANDROID_HOME) { $Sdk = $env:ANDROID_HOME }
$localProps = Join-Path $Repo "local.properties"
if (-not (Test-Path $localProps)) {
    # Tells Gradle where the Android SDK is. Machine-specific, so it is gitignored.
    "sdk.dir=" + ($Sdk -replace '\\', '\\\\') | Set-Content -Encoding ASCII $localProps
    Write-Host "Wrote local.properties (sdk.dir=$Sdk)"
}
$Adb = Join-Path $Sdk "platform-tools\adb.exe"
if (-not (Test-Path $Adb)) { $Adb = "adb" }
$env:JAVA_HOME = $Jdk
$ErrorActionPreference = "Continue"
$devices = & $Adb devices | Select-String "\tdevice$"
$ErrorActionPreference = "Stop"
if (-not $devices) { throw "No phone found by adb. Plug it in, unlock it, accept 'Allow USB debugging', then run '$Adb devices'." }
