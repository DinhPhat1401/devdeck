#Requires -Version 7.4
param([Parameter(Mandatory)][string]$Serial, [Parameter(Mandatory)][string]$AdbPath,
      [string]$AgentDll, [string]$BackendJar, [string]$MainApk, [string]$TestApk, [int]$ExpectedTests=5)
# Explicitly authorized physical-device fixture; never clears real app data or registers Windows startup/firewall rules.
$ErrorActionPreference = 'Stop'
$workspace = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
. "$workspace/scripts/production-common.ps1"
if (!$AgentDll) { $AgentDll = "$workspace/.tools/phase92-agent/bin/DevDeck.Agent/release/DevDeck.Agent.dll" }
if (!$BackendJar) { $BackendJar = "$workspace/backend/target/backend-0.1.0.jar" }
if (!$MainApk) { $MainApk = "$workspace/frontend/android/app/build/outputs/apk/debug/app-debug.apk" }
if (!$TestApk) { $TestApk = "$workspace/frontend/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk" }
foreach ($path in @($AdbPath,$AgentDll,$BackendJar,$MainApk,$TestApk)) { if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw 'Build the isolated fixture components and APKs first.' } }
if ($Serial -match ':|^emulator-' -or $Serial -notmatch '^[A-Za-z0-9_.-]{1,128}$') { throw 'Explicit physical USB selection required.' }
foreach ($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()) {
    if ($listener.Port -in @(18000,18765,18444,18443)) { throw 'An isolated fixture port is occupied. No existing process was changed.' }
}
$fixtureRoot = Join-Path $workspace ('.tools/phase92-physical-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $fixtureRoot | Out-Null
$agent = $backend = $instrument = $null
$evidence = [ordered]@{fixture='Phase 9.2 isolated physical Android';installedWithDataRetained=$false;ownerApproval=$false;instrumentation='not run';usbRestoration='not run';cleanup='pending'}
function Wait-Fixture($Process,[int]$Port,[string]$Path,[string]$Token) {
    for ($i=0;$i -lt 100;$i++) {
        $Process.Refresh(); if ($Process.HasExited) { throw 'Fixture component exited before health verification.' }
        try { if (Invoke-Local $Port $Path $Token) { return } } catch {}
        Start-Sleep -Milliseconds 300
    }
    throw 'Fixture startup timed out.'
}
try {
    & "$workspace/scripts/setup.ps1" -Production -DataRoot $fixtureRoot | Out-Null
    $config = Get-Content -LiteralPath "$fixtureRoot/production.json" -Raw | ConvertFrom-Json -AsHashtable
    $config.httpPort=18000; $config.agentPort=18765; $config.usbPort=18444; $config.wifiPort=18443; $config.wifiEnabled=$false; $config.adbPath=$AdbPath
    Write-JsonAtomic "$fixtureRoot/production.json" $config
    $secret = Get-ProductionSecrets $fixtureRoot
    $agentEnv = @{DEVDECK_AGENT_TOKEN=$secret.agent; DEVDECK_AGENT_PORT='18765'; DEVDECK_ADB_PATH=$AdbPath; DEVDECK_ADB_USB_PORT='18444'; DEVDECK_ADB_SELECTION_FILE="$fixtureRoot/adb-device.json"; DEVDECK_OPERATOR_TOKEN=$null; DEVDECK_TLS_KEYSTORE_PASSWORD=$null}
    $dotnet = "$workspace/.tools/dotnet/dotnet.exe"
    $agent = Start-Process $dotnet -ArgumentList ('"{0}"' -f $AgentDll) -Environment $agentEnv -WorkingDirectory $fixtureRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$fixtureRoot/agent.log" -RedirectStandardError "$fixtureRoot/agent-error.log"
    Wait-Fixture $agent 18765 '/internal/health' $secret.agent
    $register = @{serial=$Serial;devicePort=18444;hostPort=18444}|ConvertTo-Json -Compress
    $mapping = Invoke-RestMethod 'http://127.0.0.1:18765/internal/adb/register' -Method Post -Headers @{Authorization="Bearer $($secret.agent)"} -ContentType 'application/json' -Body $register -NoProxy -MaximumRedirection 0 -TimeoutSec 20
    if (!$mapping.available) { throw 'The selected physical USB tunnel was not verified.' }
    $evidence.usbRestoration='registered and verified by C# owner'
    $backendEnv = @{SPRING_PROFILES_ACTIVE='prod';SERVER_ADDRESS='127.0.0.1';SERVER_PORT='18000';DEVDECK_AGENT_PORT='18765';DEVDECK_AGENT_TOKEN=$secret.agent;DEVDECK_OPERATOR_TOKEN=$secret.operator;DEVDECK_DEVICE_TOKEN=$null;DEVDECK_PAIRING_CODE=$null;DEVDECK_PAIRING_EXPIRES_AT=$null;DEVDECK_NETWORK_ENABLED='false';DEVDECK_USB_TLS_ENABLED='true';DEVDECK_USB_PORT='18444';DEVDECK_WIFI_PORT='18443';DEVDECK_TLS_KEYSTORE="$fixtureRoot/server.p12";DEVDECK_TLS_KEYSTORE_PASSWORD=$secret.tls;DEVDECK_TLS_KEYSTORE_TYPE='PKCS12';DEVDECK_WEB_ENABLED='false';DEVDECK_LAN_POLICY_FILE="$fixtureRoot/lan-policy.json";DEVDECK_BACKEND_LOG="$fixtureRoot/backend.jsonl"}
    foreach ($entry in @{APPS='apps.json';DEVICES='paired-devices.json';SERVER_ID='server-id';PAIRING_STATE='pairing-state';MACRO_STATE='macros-state.json';PROCESSES='processes.json';PROCESS_OWNERSHIP='process-ownership.json';WORKSPACES='workspaces.json';DASHBOARD='dashboard.json'}.GetEnumerator()) { $backendEnv["DEVDECK_$($entry.Key)_FILE"]=Join-Path $fixtureRoot $entry.Value }
    $backend = Start-Process (Get-Command java.exe).Source -ArgumentList ('-jar "{0}"' -f $BackendJar) -WorkingDirectory $fixtureRoot -Environment $backendEnv -WindowStyle Hidden -PassThru -RedirectStandardOutput "$fixtureRoot/backend.log" -RedirectStandardError "$fixtureRoot/backend-error.log"
    Wait-Fixture $backend 18000 '/api/v1/health' ''
    $installMain = & $AdbPath -s $Serial install -r $MainApk 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'Android rejected the debug APK. No uninstall or data reset was attempted.' }
    $installTest = & $AdbPath -s $Serial install -r -t $TestApk 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'Android rejected the test APK. Unlock and approve USB installation before retrying.' }
    $evidence.installedWithDataRetained=$true
    $payload = (Invoke-Local 18000 '/api/v1/local/pairing/open' $secret.operator 'POST').data
    $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(($payload | ConvertTo-Json -Compress)))
    $start = [Diagnostics.ProcessStartInfo]::new($AdbPath)
    $start.UseShellExecute=$false; $start.CreateNoWindow=$true; $start.RedirectStandardOutput=$true; $start.RedirectStandardError=$true
    foreach ($arg in @('-s',$Serial,'shell','am','instrument','-w','-e','devdeckProvisioning',$encoded,'com.devdeck.app.test/androidx.test.runner.AndroidJUnitRunner')) { $start.ArgumentList.Add($arg) }
    $instrument = [Diagnostics.Process]::Start($start)
    $stdout = $instrument.StandardOutput.ReadToEndAsync(); $stderr=$instrument.StandardError.ReadToEndAsync()
    $deadline = [DateTime]::UtcNow.AddSeconds(75)
    while (!$instrument.HasExited -and [DateTime]::UtcNow -lt $deadline) {
        $pending = (Invoke-Local 18000 '/api/v1/local/pairing/pending' $secret.operator).data
        if ($pending -and $pending.state -eq 'PENDING' -and $pending.deviceName -eq 'Isolated Android security test') {
            Start-Sleep -Seconds 2
            $decision=@{approve=$true;profile='MONITOR_ONLY'}|ConvertTo-Json -Compress
            $null=Invoke-RestMethod ("http://127.0.0.1:18000/api/v1/local/pairing/{0}/decision" -f $pending.requestId) -Method Post -Headers @{Authorization="Bearer $($secret.operator)"} -ContentType 'application/json' -Body $decision -NoProxy -MaximumRedirection 0 -TimeoutSec 3
            $evidence.ownerApproval=$true
        }
        Start-Sleep -Milliseconds 250; $instrument.Refresh()
    }
    if (!$instrument.HasExited) { $instrument.Kill(); throw 'Isolated instrumentation exceeded its bounded timeout.' }
    $raw = $stdout.GetAwaiter().GetResult() + $stderr.GetAwaiter().GetResult()
    $sanitized = $raw.Replace($encoded,'[redacted provisioning]').Replace($payload.pairingCode,'[redacted pairing secret]')
    [IO.File]::WriteAllText("$fixtureRoot/instrumentation-sanitized.txt", $sanitized)
    if ($instrument.ExitCode -ne 0 -or $sanitized -notmatch ('OK \(' + $ExpectedTests + ' tests\)') -or $sanitized -match 'FAILURES!!!|INSTRUMENTATION_FAILED') { throw 'Physical instrumentation did not pass all expected tests. Inspect sanitized fixture output.' }
    $evidence.instrumentation="$ExpectedTests passed: isolated storage, QR validation, real TLS/hostname, owner approval, rotation/revocation"
    $null=Invoke-Local 18765 '/internal/shutdown' $secret.agent 'POST'
    if (!$agent.WaitForExit(15000)) { throw 'Agent controlled shutdown did not finish.' }
    # Keep the approved selection; restarting the same owner must restore the dedicated mapping without prompts.
    $agent.Dispose(); $agent=$null
    $agent=Start-Process $dotnet -ArgumentList ('"{0}"' -f $AgentDll) -Environment $agentEnv -WorkingDirectory $fixtureRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$fixtureRoot/agent-restart.log" -RedirectStandardError "$fixtureRoot/agent-restart-error.log"
    Wait-Fixture $agent 18765 '/internal/health' $secret.agent
    $restored=$false
    for ($i=0;$i -lt 40;$i++) { if ((Invoke-Local 18765 '/internal/adb/status' $secret.agent).available) { $restored=$true; break }; Start-Sleep -Milliseconds 300 }
    if (!$restored) { throw 'The approved mapping did not restore after Agent restart.' }
    $evidence.usbRestoration='physical USB mapping restored after owned Agent restart without prompts'
} finally {
    foreach ($item in @(@{process=$backend;port=18000;path='/api/v1/local/shutdown';token=$secret.operator},@{process=$agent;port=18765;path='/internal/shutdown';token=$secret.agent})) {
        if ($item.process) {
            $item.process.Refresh()
            if (!$item.process.HasExited) { try { $null=Invoke-Local $item.port $item.path $item.token 'POST' } catch {}; if (!$item.process.WaitForExit(15000)) { $item.process.Kill(); $null=$item.process.WaitForExit(5000) } }
            $item.process.Dispose()
        }
    }
    if ($instrument) { if (!$instrument.HasExited) { $instrument.Kill(); $instrument.WaitForExit() }; $instrument.Dispose() }
    $evidence.cleanup='Owned fixture processes stopped; only owned mapping cleanup requested. Real app pairing/data retained; no startup/firewall changes.'
    Write-JsonAtomic "$fixtureRoot/result.json" $evidence
    $evidence | ConvertTo-Json -Compress
    Write-Host "Sanitized fixture evidence: $fixtureRoot"
}
