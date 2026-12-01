# Creates the release signing key, once. Joshua runs it, because it asks for a password:
#   powershell -ExecutionPolicy Bypass -File tools\release\new-key.ps1
# Everything is written to %USERPROFILE%\.uprzx-release, outside the repository:
#   uprzx-release.jks   the key. BACK THIS UP, with the password: without it, installed apps can never be updated.
#   password.txt        the password, encrypted by Windows so only this Windows user on this PC can read it.
. (Join-Path $PSScriptRoot "common.ps1")

if (Test-Path $KeyFile) { throw "There is already a key: $KeyFile. Not replacing it." }
$first = Read-Host "New password for the signing key (6 characters or more)" -AsSecureString
$again = Read-Host "Same password again" -AsSecureString
$plain = ConvertTo-Plain $first
if ($plain -cne (ConvertTo-Plain $again)) { throw "The two passwords are different. Nothing was created." }
if ($plain.Length -lt 6) { throw "Too short. Nothing was created." }

New-Item -ItemType Directory -Force $KeyDir | Out-Null
$env:UPRZX_KS_PASS = $plain
try {
    Invoke-Checked "keytool" { & keytool -genkeypair -keystore $KeyFile -storetype PKCS12 -alias $KeyAlias -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=UPR ZX for Android (unofficial)" "-storepass:env" UPRZX_KS_PASS }
} finally { $env:UPRZX_KS_PASS = $null }
ConvertFrom-SecureString $first | Set-Content -Encoding ascii $PassFile
Write-Host ""
Write-Host "Created $KeyFile"
Write-Host "Back it up now (USB stick or cloud drive), and keep the password in your password manager."
