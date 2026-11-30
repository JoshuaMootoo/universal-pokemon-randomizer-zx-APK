# Deletes ROMs from the app's folder on the phone. With arguments, only matching files; without, all of them.
. (Join-Path $PSScriptRoot "common.ps1")
if ($args.Count -eq 0) { & $Adb shell "rm -f $DeviceDir/testroms/*" }
else { foreach ($a in $args) { & $Adb shell "rm -f '$DeviceDir/testroms/'*'$a'*" } }
& $Adb shell ls -l "$DeviceDir/testroms"
& $Adb shell df -h /sdcard
