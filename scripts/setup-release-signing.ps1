<#
.SYNOPSIS
Generates a consistent local Android release keystore (gitignored), saves signing config into local.properties,
and optionally pushes the 4 signing secrets to GitHub Actions so OTA updates always upgrade in-place.
#>
param(
    [string]$KeyAlias = "netroretic",
    [string]$Repo = "baref00t-au/netro-retic-android"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$keystorePath = Join-Path $projectRoot "release.keystore"
$localPropsPath = Join-Path $projectRoot "local.properties"

$jbrKeytool = "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
$keytool = if (Test-Path $jbrKeytool) { $jbrKeytool } else { (Get-Command keytool -ErrorAction Stop).Source }

Write-Host ""
Write-Host "=== Netro Retic - One-Time Release Signing Setup ===" -ForegroundColor Cyan
Write-Host "Both release.keystore and local.properties are gitignored and stay strictly on your machine." -ForegroundColor Gray
Write-Host ""

$securePwd = Read-Host -Prompt "Choose a keystore password (min 6 chars, input hidden)" -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePwd)
try {
    $pwdPlain = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr).Trim()
} finally {
    [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}

if ($pwdPlain.Length -lt 6) {
    Write-Host "Password must be at least 6 characters." -ForegroundColor Red
    exit 1
}

if (-not (Test-Path $keystorePath)) {
    Write-Host "Generating 2048-bit RSA release keystore..." -ForegroundColor Cyan
    & $keytool -genkeypair -v `
        -keystore $keystorePath `
        -alias $KeyAlias `
        -keyalg RSA `
        -keysize 2048 `
        -validity 10000 `
        -storepass $pwdPlain `
        -keypass $pwdPlain `
        -dname "CN=Netro Retic, OU=Personal, O=Netro Retic, L=Perth, S=WA, C=AU"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
} else {
    Write-Host "Using existing release.keystore at $keystorePath" -ForegroundColor Yellow
}

# Save signing properties into local.properties (gitignored)
$escapedPath = $keystorePath.Replace("\", "\\")
$lines = if (Test-Path $localPropsPath) { Get-Content $localPropsPath } else { @() }
$filtered = $lines | Where-Object { $_ -notmatch '^signing\.' }
$updated = @($filtered) + @(
    "signing.storeFile=$escapedPath",
    "signing.storePassword=$pwdPlain",
    "signing.keyAlias=$KeyAlias",
    "signing.keyPassword=$pwdPlain"
)
Set-Content -Path $localPropsPath -Value $updated -Encoding UTF8
Write-Host "Saved signing.* settings into local.properties (gitignored)." -ForegroundColor Green

$base64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystorePath))

if (Get-Command gh -ErrorAction SilentlyContinue) {
    $upload = Read-Host "Upload the 4 signing secrets to GitHub Actions ($Repo) via gh CLI now? (Y/n)"
    if ($upload -notin @("n", "N", "no", "NO")) {
        $base64 | gh secret set KEYSTORE_BASE64 --repo $Repo
        $pwdPlain | gh secret set KEYSTORE_PASSWORD --repo $Repo
        $KeyAlias | gh secret set KEY_ALIAS --repo $Repo
        $pwdPlain | gh secret set KEY_PASSWORD --repo $Repo
        Write-Host "GitHub Actions secrets configured! Pushing any v* tag will now publish signed release APKs." -ForegroundColor Green
    }
} else {
    Write-Host ""
    Write-Host "Tip: Install GitHub CLI (gh) or manually add these 4 Actions secrets in GitHub Settings:" -ForegroundColor Yellow
    Write-Host "  - KEYSTORE_BASE64  (copied to clipboard below)"
    Write-Host "  - KEYSTORE_PASSWORD"
    Write-Host "  - KEY_ALIAS = $KeyAlias"
    Write-Host "  - KEY_PASSWORD"
    $base64 | Set-Clipboard
    Write-Host "KEYSTORE_BASE64 has been copied to your clipboard." -ForegroundColor Green
}

$pwdPlain = $null
$base64 = $null
