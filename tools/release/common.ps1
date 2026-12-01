# Shared by new-key.ps1 and release.ps1.
$ErrorActionPreference = "Stop"
$Repo = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$KeyDir = Join-Path $env:USERPROFILE ".uprzx-release"
$KeyFile = Join-Path $KeyDir "uprzx-release.jks"
$PassFile = Join-Path $KeyDir "password.txt"
$KeyAlias = "uprzx"
$Sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$BuildTools = (Get-ChildItem (Join-Path $Sdk "build-tools") -Directory | Sort-Object { [version]$_.Name } | Select-Object -Last 1).FullName

function ConvertTo-Plain([System.Security.SecureString]$s) {
    (New-Object System.Net.NetworkCredential("", $s)).Password
}

# Runs a program and throws if it fails (PowerShell does not do that by itself).
function Invoke-Checked([string]$what, [scriptblock]$block) {
    # Gradle and git write notes to stderr; Windows PowerShell 5.1 would treat those as errors.
    $old = $ErrorActionPreference; $ErrorActionPreference = "Continue"
    try { & $block } finally { $ErrorActionPreference = $old }
    if ($LASTEXITCODE -ne 0) { throw "$what failed (exit code $LASTEXITCODE)" }
}
