# Copies chosen ROMs from testroms\ to the app's folder on the phone (for the on-device golden test).
#   powershell -ExecutionPolicy Bypass -File tools\device\push-testroms.ps1 "Red Version" "HeartGold"
# Each argument is part of a file name. The app must be installed first (run-device-golden.ps1 installs it).
# ROMs stay inside the app's own folder; uninstalling the app deletes them.
. (Join-Path $PSScriptRoot "common.ps1")
# Copy the script arguments: inside a script block such as Where-Object { }, $args means that block's own (empty) arguments.
$names = @($args)
if ($names.Count -eq 0) { throw "Name at least one ROM, e.g.  push-testroms.ps1 `"Red Version`"" }
$roms = Get-ChildItem -File (Join-Path $Repo "testroms") | Where-Object { $n = $_.Name; ($names | Where-Object { $n -like "*$_*" }) }
if (-not $roms) { throw "No file in testroms\ matches: $($names -join ', ')" }
& $Adb shell mkdir -p "$DeviceDir/testroms"
# adb creates the folder as the "shell" user (drwxrws---), which the app cannot list; open it up.
& $Adb shell chmod 777 "$DeviceDir/testroms"
foreach ($r in $roms) {
    Write-Host "Pushing $($r.Name) ($([math]::Round($r.Length / 1MB)) MB)..."
    & $Adb push $r.FullName "$DeviceDir/testroms/$($r.Name)"
    if ($LASTEXITCODE -ne 0) { throw "adb push failed for $($r.Name)" }
}
Write-Host "ROMs on the phone now:"
& $Adb shell ls -l "$DeviceDir/testroms"
& $Adb shell df -h /sdcard
