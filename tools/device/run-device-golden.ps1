# Builds and installs the app and its test APK, then runs GoldenDeviceTest on the phone and shows the results.
#   powershell -ExecutionPolicy Bypass -File tools\device\run-device-golden.ps1 [-Profiles none,typical,max] [-Rom "HeartGold"]
# The ROMs must already be on the phone (push-testroms.ps1). Results: testroms\golden-work\device\device-results.tsv
param([string]$Profiles = "none,typical,max", [string]$Rom = "")
. (Join-Path $PSScriptRoot "common.ps1")

# 1. Build and install (installing does not delete ROMs already pushed to the app's folder).
& (Join-Path $Repo "gradlew.bat") ":app:installDebug" ":app:installDebugAndroidTest" "--console=plain" "-q"
if ($LASTEXITCODE -ne 0) { throw "Build or install failed" }

# 2. The reference and the profiles, fresh every run.
& $Adb shell mkdir -p "$DeviceDir/golden"
# adb creates the folder as the "shell" user (drwxrws---), which the app cannot list; open it up.
& $Adb shell chmod 777 "$DeviceDir/golden"
& $Adb push (Join-Path $Repo "tools\golden\profiles.tsv") "$DeviceDir/golden/profiles.tsv" | Out-Null
& $Adb push (Join-Path $Repo "tools\golden\manifests\baseline.tsv") "$DeviceDir/golden/baseline.tsv" | Out-Null

# 3. Run (am instrument, not connectedAndroidTest: that would uninstall the app and delete the pushed ROMs).
$instArgs = @("shell", "am", "instrument", "-w", "-r", "-e", "class", "$Pkg.GoldenDeviceTest", "-e", "profiles", $Profiles)
if ($Rom) { $instArgs += @("-e", "rom", "'$Rom'") }
$instArgs += "$Pkg.test/androidx.test.runner.AndroidJUnitRunner"
Write-Host "Running on the phone (keep it plugged in and unlocked; 3DS cases take minutes each)..."
$out = & $Adb @instArgs
$out | Select-String "INSTRUMENTATION_STATUS: stack=|AssumptionViolated|OK \(|FAILURES!!!|Tests run:|INSTRUMENTATION_CODE|shortMsg|longMsg" | ForEach-Object { $_.Line }

# 4. Results.
$local = Join-Path $Repo "testroms\golden-work\device"
New-Item -ItemType Directory -Force $local | Out-Null
$resultsFile = Join-Path $local "device-results.tsv"
Remove-Item -ErrorAction SilentlyContinue $resultsFile
$ErrorActionPreference = "Continue"
& $Adb pull "$DeviceDir/results/device-results.tsv" $resultsFile 2>&1 | Out-Null
$ErrorActionPreference = "Stop"
if (-not (Test-Path $resultsFile)) {
    Write-Host "No results file on the phone: the test was skipped or stopped before any case ran (see the lines above)."
    exit 2
}
$rows = Import-Csv -Delimiter "`t" (Join-Path $local "device-results.tsv")
$rows | Select-Object -Last 30 | Format-Table rom, profile, seed, status, match, seconds, peakJavaHeapMB, peakPssMB, peakTempMB, outputMB -AutoSize | Out-String -Width 250
