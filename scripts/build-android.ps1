#Requires -Version 7.4
param([switch]$UseExistingWeb,[string]$SigningKeystore,[string]$KeyAlias)
. "$PSScriptRoot/common.ps1"
& "$PSScriptRoot/check-release-version.ps1"
$version = (Get-Content -LiteralPath "$Root/config/release.json" -Raw | ConvertFrom-Json).version
& "$PSScriptRoot/prepare-notices.ps1"
if (!$UseExistingWeb) { Invoke-Checked 'npm.cmd' @('--prefix',$Frontend,'run','build') }
Push-Location $Frontend
try {
    Invoke-Checked 'npx.cmd' @('--no-install','cap','sync','android')
    Push-Location android
    try { Invoke-Checked '.\gradlew.bat' @('testDebugUnitTest',':app:testReleaseUnitTest','assembleDebug',':app:assembleDebugAndroidTest','assembleRelease','--no-daemon','--console=plain') }
    finally { Pop-Location }
} finally { Pop-Location }
$out = Join-Path $Root 'dist/android'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$apk = Join-Path $Frontend 'android/app/build/outputs/apk'
Copy-Item -LiteralPath (Join-Path $apk 'debug/app-debug.apk') -Destination (Join-Path $out "DEVDECK-$version-debug.apk")
$unsigned = Join-Path $out "DEVDECK-$version-release-unsigned.apk"
Copy-Item -LiteralPath (Join-Path $apk 'release/app-release-unsigned.apk') -Destination $unsigned
if ($SigningKeystore) {
    $sdk = $env:ANDROID_HOME
    if (!$sdk) { $sdk = $env:ANDROID_SDK_ROOT }
    if (!$sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
    $tools = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory | Where-Object Name -match '^\d+\.\d+\.\d+$' |
        Sort-Object { [Version]$_.Name } -Descending | Select-Object -First 1
    $signer = Join-Path $tools.FullName 'apksigner.bat'
    $signed = Join-Path $out "DEVDECK-$version-release.apk"
    $arguments = @('sign','--ks',(Resolve-Path -LiteralPath $SigningKeystore).Path,'--out',$signed)
    if ($KeyAlias) { $arguments += @('--ks-key-alias',$KeyAlias) }
    Invoke-Checked $signer ($arguments + $unsigned)
    Invoke-Checked $signer @('verify','--verbose',$signed)
}
Get-ChildItem -LiteralPath $out -Filter '*.apk' | Get-FileHash -Algorithm SHA256
