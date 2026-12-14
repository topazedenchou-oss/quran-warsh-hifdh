# Portable Android build & test environment for this workspace
$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$EnvDir = Join-Path $RootDir ".android-env"

$env:JAVA_HOME = Join-Path $EnvDir "jdk-17"
$env:ANDROID_HOME = Join-Path $EnvDir "android-sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

$PathsToAdd = @(
    (Join-Path $env:JAVA_HOME "bin"),
    (Join-Path $env:ANDROID_HOME "cmdline-tools\latest\bin"),
    (Join-Path $env:ANDROID_HOME "platform-tools"),
    (Join-Path $env:ANDROID_HOME "build-tools\34.0.0")
)

$env:PATH = ($PathsToAdd -join ";") + ";" + $env:PATH

Write-Host "Android portable environment loaded:" -ForegroundColor Green
Write-Host "  JAVA_HOME    = $env:JAVA_HOME"
Write-Host "  ANDROID_HOME = $env:ANDROID_HOME"
