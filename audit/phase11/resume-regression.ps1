#Requires -Version 7.4
param([switch]$VerifyBrightness)
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $workspace ('.tools/phase11-remediation-'+[guid]::NewGuid().ToString('N'))
$application=Join-Path $fixture 'application';$profile=Join-Path $fixture 'private-data'
New-Item -ItemType Directory -Path $application -Force|Out-Null
$candidate=Join-Path $workspace 'dist/release/1.10.0-rc.1'
& "$workspace/scripts/verify-release.ps1" -CandidateDirectory $candidate|Out-Null
[IO.Compression.ZipFile]::ExtractToDirectory("$candidate/DEVDECK-1.10.0-rc.1-windows.zip",$application)
# Explicit test overlay: these are not newly packaged/signed release artifacts.
Copy-Item -LiteralPath "$workspace/backend/target/backend.jar" -Destination "$application/backend/devdeck.jar"
Get-ChildItem -LiteralPath "$workspace/.tools/phase11-resume-agent-publish"|Copy-Item -Destination "$application/agent" -Recurse -Force
Copy-Item -LiteralPath "$workspace/scripts/benchmark-host.ps1","$workspace/scripts/autostart.ps1" -Destination "$application/scripts" -Force
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(19880,19865,19844,19843)){throw 'Remediation ports occupied; no process changed.'}}
. "$application/scripts/production-common.ps1"
& "$application/scripts/setup.ps1" -Production -DataRoot $profile|Out-Null
$config=Get-ProductionConfig $profile;$config.httpPort=19880;$config.agentPort=19865;$config.usbPort=19844;$config.wifiPort=19843;$config.wifiEnabled=$false
Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile;$started=$false;$original=$null;$attempted=$false;$hardware=@()
function ReadPanels { @((Invoke-Local 19880 '/api/v1/displays' $browser).data) }
function SetBrightness([string]$Id,[int]$Value) {
    $null=Invoke-RestMethod ("http://127.0.0.1:19880/api/v1/displays/$Id/brightness") -Method Put -Headers @{Authorization="Bearer $browser"} -Body (@{brightness=$Value}|ConvertTo-Json -Compress) -ContentType 'application/json' -NoProxy -MaximumRedirection 0 -TimeoutSec 8
}
try {
    & "$application/scripts/start.ps1" -DataRoot $profile|Out-Null;$started=$true
    $before=(Invoke-Local 19880 '/api/v1/local/monitor' $secret.operator).data.preference
    & "$application/scripts/benchmark-host.ps1" -DataRoot $profile -Seconds 5 -Samples 1 -OutputPath "$profile/benchmark.json"
    $after=(Invoke-Local 19880 '/api/v1/local/monitor' $secret.operator).data.preference
    $measure=Get-Content -LiteralPath "$profile/benchmark.json" -Raw|ConvertFrom-Json
    if($before -ne $after -or @($measure.observations).Count -ne 3){throw 'Real benchmark did not complete/restore preference'}
    $browser=(Invoke-Local 19880 '/api/v1/local/browser-session' $secret.operator POST).data.token
    $panels=ReadPanels
    $original=$panels|Where-Object {$_.kind -eq 'internal' -and $_.writable -and $null -ne $_.brightness}|Select-Object -First 1
    $hardware+=@{test='DISPLAY_DISCOVERY';status='PASS';panelCount=$panels.Count;internalCount=@($panels|Where-Object kind -EQ 'internal').Count}
    if($VerifyBrightness -and $original -and $original.brightness -gt $original.minimum) {
        $value=[int]$original.brightness-1
        try {
            $attempted=$true;SetBrightness $original.id $value
            Start-Sleep -Milliseconds 400
            $readback=ReadPanels|Where-Object id -EQ $original.id
            if($readback.brightness -ne $value){throw 'Requested brightness not read back'}
            $hardware+=@{test='INTERNAL_BRIGHTNESS';status='PASS';original=$original.brightness;requested=$value;actual=$readback.brightness}
        } finally {
            SetBrightness $original.id ([int]$original.brightness)
            Start-Sleep -Milliseconds 400
            $readback=ReadPanels|Where-Object id -EQ $original.id
            if($readback.brightness -ne $original.brightness){throw 'Original brightness restoration not confirmed'}
            $hardware+=@{test='BRIGHTNESS_RESTORE';status='PASS';restored=$readback.brightness}
            $attempted=$false
        }
    } else {$hardware+=@{test='INTERNAL_BRIGHTNESS';status='NOT_PERFORMED';reason='No approved writable internal panel above configured safe minimum, or write flag not supplied.'}}
    $protocol=@{dataRoot=$profile;ownerToken=$secret.operator}|ConvertTo-Json -Compress|node "$workspace/scripts/tests/phase92-host-smoke.mjs"
    if($LASTEXITCODE -ne 0){throw 'Patched-backend harmless protocol regression failed'}
    @{testScope='PATCHED_TEST_OVERLAY_NOT_RELEASE';backendSha256=(Get-FileHash "$application/backend/devdeck.jar").Hash;agentSha256=(Get-FileHash "$application/agent/DevDeck.Agent.dll").Hash;benchmark=@{status='PASS';modeSamples=3;preferenceRestored=$true;source='Actual updated benchmark script; no fabricated values exported'};hardware=$hardware;protocol=(($protocol|Out-String)|ConvertFrom-Json);approval='Existing explicit approval: safe volume/mute/brightness followed by restore; only internal brightness was written';unexecuted=@('audio already verified','external monitor writes','media','microphone','G-Helper','real macros','installer/Android install','startup/firewall changes','physical Wi-Fi/USB switch')}|ConvertTo-Json -Depth 8|Set-Content "$PSScriptRoot/resume/live-regression.json"
    'PASS: patched benchmark/preference restoration, real public display discovery, requested internal brightness readback/restore (if available), TLS/owner/SSE/revoke regression. Not a release build.'
} finally {
    if($attempted -and $original){try{SetBrightness $original.id ([int]$original.brightness)}catch{Write-Warning 'Brightness restoration unavailable; restore through Windows Settings.'}}
    if($started){& "$application/scripts/stop.ps1" -DataRoot $profile|Out-Null}
}
