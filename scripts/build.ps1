. "$PSScriptRoot/common.ps1"
Invoke-Checked (Get-Maven) @('-ntp', '-f', "$Root/backend/pom.xml", 'clean', 'verify')
Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'run', 'lint')
Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'test')
Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'run', 'build')
Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'run', 'e2e', '--', '--workers=1')
$agentArtifacts = Join-Path $Root '.tools/phase5-agent'
Invoke-Checked (Get-DotNet) @('build', $AgentProject, '-c', 'Release', '--artifacts-path', $agentArtifacts)
Invoke-Checked (Get-DotNet) @('test', $AgentProject, '-c', 'Release', '--no-build', '--artifacts-path', $agentArtifacts)
$androidSdk = $env:ANDROID_HOME
if (!$androidSdk) { $androidSdk = $env:ANDROID_SDK_ROOT }
if (!$androidSdk) {
    $defaultSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (Test-Path -LiteralPath $defaultSdk) { $androidSdk = $defaultSdk }
}
if ($androidSdk -and (Test-Path -LiteralPath (Join-Path $androidSdk 'platform-tools\adb.exe'))) {
    Push-Location $Frontend
    try {
        Invoke-Checked 'npx.cmd' @('cap', 'sync', 'android')
        Push-Location (Join-Path $Frontend 'android')
        try { Invoke-Checked '.\gradlew.bat' @('assembleDebug', 'assembleRelease', '--no-daemon') }
        finally { Pop-Location }
    } finally { Pop-Location }
} else {
    Write-Warning 'Android SDK Platform Tools were not found. Android APK builds were skipped.'
}
