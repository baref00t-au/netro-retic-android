<#
.SYNOPSIS
Securely saves your Netro API key into the gitignored local.properties file without echoing it or sharing it in chat.
#>
param(
    [ValidateSet("V1", "V2")]
    [string]$ApiVersion = "V2"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$localPropsPath = Join-Path $projectRoot "local.properties"

Write-Host ""
Write-Host "=== Netro Retic - Secure Key Setup ===" -ForegroundColor Cyan
Write-Host "Your key will be masked as you type and saved ONLY to the gitignored local.properties file." -ForegroundColor Gray
Write-Host ""

$secureKey = Read-Host -Prompt "Enter your Netro $ApiVersion API Key (input hidden)" -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureKey)
try {
    $plainKey = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr).Trim()
} finally {
    [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}

if ([string]::IsNullOrWhiteSpace($plainKey)) {
    Write-Host "No key entered. Aborting without changes." -ForegroundColor Yellow
    exit 1
}

# Read-only verification against Netro Public API (never prints the key)
$versionPath = if ($ApiVersion -eq "V2") { "v2" } else { "v1" }
$uri = "https://api.netrohome.com/npa/$versionPath/info.json?key=$([uri]::EscapeDataString($plainKey))"

Write-Host "Testing read-only connection to Netro API ($ApiVersion)..." -ForegroundColor Gray
try {
    $response = Invoke-RestMethod -Uri $uri -Method Get -TimeoutSec 15
    if ($response.status -eq "OK") {
        $dev = $response.data.device
        $rem = $response.meta.token_remaining
        $lim = $response.meta.token_limit
        Write-Host "Connected! Controller: $($dev.name) ($($dev.zone_num) zones, status: $($dev.status), API tokens: $rem/$lim)" -ForegroundColor Green
    } else {
        $errMsg = ($response.errors | ForEach-Object { "$($_.code): $($_.message)" }) -join "; "
        Write-Host "Netro API returned an error: $errMsg" -ForegroundColor Red
        Write-Host "Key was NOT saved. Check that you selected the matching API version (V2 for API Key, V1 for Serial Number)." -ForegroundColor Yellow
        exit 1
    }
} catch {
    Write-Host "Connection test failed: $($_.Exception.Message)" -ForegroundColor Red
    $saveAnyway = Read-Host "Save key to local.properties anyway? (y/N)"
    if ($saveAnyway -notin @("y", "Y", "yes", "YES")) {
        exit 1
    }
}

# Update local.properties while preserving sdk.dir and other entries
$lines = if (Test-Path $localPropsPath) { Get-Content $localPropsPath } else { @() }
$filtered = $lines | Where-Object { $_ -notmatch '^netro\.defaultKey=' -and $_ -notmatch '^netro\.defaultApiVersion=' }
$updated = @($filtered) + @(
    "netro.defaultKey=$plainKey",
    "netro.defaultApiVersion=$ApiVersion"
)
Set-Content -Path $localPropsPath -Value $updated -Encoding UTF8

# Clear plaintext variable from memory
$plainKey = $null

Write-Host ""
Write-Host "Saved securely to local.properties (gitignored). Rebuild the app to bundle it as your default key." -ForegroundColor Green
