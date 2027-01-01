# Builds one version from its commit, signs it, checks it, and (with -Draft) uploads it as a DRAFT GitHub release.
# A draft is visible to Joshua only, until it is published. See tools/release/README.md.
#   powershell -ExecutionPolicy Bypass -File tools\release\release.ps1 -Version 0.4.0 [-Commit <sha>] [-Draft] [-TestKey <jks>]
# -TestKey signs with a throwaway key (alias uprzx, password "android") to try the script; it refuses -Draft.
param([Parameter(Mandatory)][string]$Version, [string]$Commit = "HEAD", [switch]$Draft, [string]$TestKey = "")
. (Join-Path $PSScriptRoot "common.ps1")
$RepoName = "JoshuaMootoo/universal-pokemon-randomizer-zx-APK"
if ($TestKey -and $Draft) { throw "A build signed with a test key must never be uploaded." }
if (-not $TestKey -and -not (Test-Path $KeyFile)) { throw "No signing key. Run tools\release\new-key.ps1 once." }

# 1. The commit, its version number and the changelog must agree.
$sha = (Invoke-Checked "git rev-parse" { & git -C $Repo rev-parse --verify "$Commit^{commit}" }).Trim()
$gradle = (Invoke-Checked "git show" { & git -C $Repo show "${sha}:app/build.gradle.kts" }) -join "`n"
$found = [regex]::Match($gradle, 'versionName = "([0-9.]+)').Groups[1].Value
if ($found -ne $Version) { throw "Commit $sha is version '$found', not '$Version'" }
$changelog = [IO.File]::ReadAllText((Join-Path $Repo "CHANGELOG.md")) -replace "`r", ""
$section = [regex]::Match($changelog, "(?ms)^## $([regex]::Escape($Version)) [^\n]*\n(.*?)(?=^## |\z)").Groups[1].Value.Trim()
if (-not $section) { throw "CHANGELOG.md has no section '## $Version (date)'" }

# 2. Build from a clean copy of that commit, so nothing uncommitted can end up in the download.
$work = Join-Path ([IO.Path]::GetTempPath()) "uprzx-release\$Version"
if (Test-Path $work) { Remove-Item -Recurse -Force $work }
$src = Join-Path $work "src"
New-Item -ItemType Directory -Force $src | Out-Null
Invoke-Checked "git archive" { & git -C $Repo archive --format=zip -o (Join-Path $work "src.zip") $sha }
Expand-Archive (Join-Path $work "src.zip") $src
Set-Content -Encoding ascii (Join-Path $src "local.properties") ("sdk.dir=" + ($Sdk -replace '\\', '/'))
Push-Location $src
try { Invoke-Checked "Gradle" { & .\gradlew.bat ":app:assembleRelease" ":core:test" ":app:testDebugUnitTest" ":desktop:test" ":desktop:packageMsi" "--console=plain" "-q" } } finally { Pop-Location }

# 3. Sign.
$unsigned = Join-Path $src "app\build\outputs\apk\release\app-release-unsigned.apk"
$apk = Join-Path $work "UPR-ZX-Android-v$Version.apk"
if ($TestKey) { $ks = $TestKey; $env:UPRZX_KS_PASS = "android" }
else {
    if (-not (Test-Path $KeyFile)) { throw "No signing key. Run tools\release\new-key.ps1 once." }
    $ks = $KeyFile
    $env:UPRZX_KS_PASS = ConvertTo-Plain (Get-Content $PassFile | ConvertTo-SecureString)
}
try {
    Invoke-Checked "apksigner" { & "$BuildTools\apksigner.bat" sign --ks $ks --ks-key-alias $KeyAlias --ks-pass env:UPRZX_KS_PASS --v4-signing-enabled false --out $apk $unsigned }
} finally { $env:UPRZX_KS_PASS = $null }

# 4. Check what will be uploaded: signature, version, no INTERNET, not debuggable, always the same certificate.
$certs = (Invoke-Checked "apksigner verify" { & "$BuildTools\apksigner.bat" verify --print-certs $apk }) -join "`n"
$cert = [regex]::Match($certs, 'SHA-256 digest: ([0-9a-f]{64})').Groups[1].Value
if (-not $cert) { throw "Could not read the certificate of $apk" }
$badging = (Invoke-Checked "aapt2" { & "$BuildTools\aapt2.exe" dump badging $apk }) -join "`n"
if ($badging -notmatch "versionName='$([regex]::Escape($Version)) ") { throw "The APK has the wrong version name" }
if ($badging -match "android\.permission\.INTERNET") { throw "The APK asks for INTERNET (BUILD_SPEC hard rule 4)" }
if ($badging -match "application-debuggable") { throw "The APK is debuggable" }
if (-not $TestKey) {
    # The first release records the certificate; every later one must match it.
    $certFile = Join-Path $PSScriptRoot "certificate-sha256.txt"
    if (-not (Test-Path $certFile)) { Set-Content -Encoding ascii $certFile $cert; Write-Host "Wrote $certFile, commit it." }
    elseif ((Get-Content $certFile -Raw).Trim() -ne $cert) { throw "Signed with a different key than earlier releases: $cert" }
}
$hash = (Get-FileHash -Algorithm SHA256 $apk).Hash.ToLower()
Write-Host "Built $apk`n  commit $sha`n  SHA-256 $hash`n  certificate $cert"

# The Windows installer. It is not signed: that needs a paid certificate. jpackage puts the version in the file name.
$built = Join-Path $src "desktop\build\compose\binaries\main\msi\UPR ZX-$Version.msi"
if (-not (Test-Path $built)) { throw "No Windows installer with version $Version was built" }
$msi = Join-Path $work "UPR-ZX-Windows-v$Version.msi"
Copy-Item $built $msi
$msiHash = (Get-FileHash -Algorithm SHA256 $msi).Hash.ToLower()
Write-Host "Built $msi`n  SHA-256 $msiHash"

# 5. Release notes: how to install, the changelog section, credits, checksum.
$template = @'
- **Android** (8.0 or newer): download `{APK}` below and open it on your phone.
- **Windows** (10 or 11, 64-bit): download `{MSI}` below and open it. It needs no Java. Windows may warn about an unknown publisher, because the installer is not signed: choose More info, then Run anyway.

The [README](https://github.com/{REPO}#install) has the steps, and the [changelog](https://github.com/{REPO}/blob/master/CHANGELOG.md) lists every version. No ROMs are included.

# Changes

{CHANGES}

---
**Unofficial** version for Android and Windows of [Universal Pokemon Randomizer ZX](https://github.com/Ajarmar/universal-pokemon-randomizer-zx) by Ajarmar and contributors, based on the Universal Pokemon Randomizer by Dabomstew. Please do not report problems with this app to them. Licence: GPLv3. The source code of this version is commit {SHA}, also attached below.

SHA-256 of `{APK}`: `{HASH}`

SHA-256 of `{MSI}`: `{MSIHASH}`
'@
$notes = $template.Replace("{APK}", (Split-Path $apk -Leaf)).Replace("{REPO}", $RepoName).Replace("{CHANGES}", $section).Replace("{SHA}", $sha).Replace("{HASH}", $hash).Replace("{MSI}", (Split-Path $msi -Leaf)).Replace("{MSIHASH}", $msiHash)
$notesFile = Join-Path $work "notes.md"
[IO.File]::WriteAllText($notesFile, ($notes -replace "`r", ""))
Write-Host "Notes $notesFile"

# 6. Draft release. GitHub creates the tag v<version> on that commit when the draft is published.
if ($Draft) {
    Invoke-Checked "Check that the commit is pushed to master" { & git -C $Repo merge-base --is-ancestor $sha origin/master }
    # 0.x are test versions; from 1.0.0 the newest one is the main download ("Latest") on the releases page.
    $kind = if ($Version.StartsWith("0.")) { "--prerelease" } else { "--latest" }
    Invoke-Checked "gh release create" { & gh release create "v$Version" $apk $msi --repo $RepoName --draft $kind --target $sha --title "UPR ZX v$Version for Android and Windows" --notes-file $notesFile }
}
