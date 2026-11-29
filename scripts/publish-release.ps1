<#
.SYNOPSIS
Builds an APK using your local signing key and publishes a GitHub Release so installed phones auto-update in-place.
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$Version,
    [string]$Notes = "Bug fixes and improvements."
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

$tag = if ($Version.StartsWith("v")) { $Version } else { "v$Version" }
$jbr = "C:\Program Files\Android\Android Studio\jbr"
if (Test-Path "$jbr\bin\java.exe") {
    $env:JAVA_HOME = $jbr
    $env:PATH = "$jbr\bin;$env:PATH"
}

Write-Host "Running unit tests and building APK for $tag..." -ForegroundColor Cyan
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon

$apkSource = Join-Path $projectRoot "app\build\outputs\apk\debug\app-debug.apk"
$apkOut = Join-Path $projectRoot "netro-retic-$tag.apk"
Copy-Item -Path $apkSource -Destination $apkOut -Force

if (Get-Command gh -ErrorAction SilentlyContinue) {
    Write-Host "Publishing GitHub Release $tag via gh CLI..." -ForegroundColor Green
    gh release create $tag $apkOut --title "Netro Retic $tag" --notes $Notes
    Remove-Item -Force $apkOut
    Write-Host "Published! Phones running an older version will be prompted to update on next open." -ForegroundColor Green
} else {
    Write-Host "gh CLI not found. Upload this APK to GitHub Releases under tag '$tag':" -ForegroundColor Yellow
    Write-Host "  $apkOut" -ForegroundColor White
}
