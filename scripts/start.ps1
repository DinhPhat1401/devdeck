#Requires -Version 7.4
param([string]$DataRoot, [switch]$Foreground)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$config = Get-ProductionConfig $DataRoot
if (!$Foreground) {
    $prior = Get-RunState $DataRoot
    if ($prior -and (Get-OwnedProcess $prior.manager)) { throw 'DEVDECK production is already running or starting.' }
    $quotedRoot = '"' + $DataRoot + '"'
    $script = '"' + $PSCommandPath + '"'
    $manager = Start-Process (Join-Path $PSHOME 'pwsh.exe') -ArgumentList @('-NoProfile','-File',$script,'-DataRoot',$quotedRoot,'-Foreground') -WindowStyle Hidden -PassThru
    $deadline = [DateTime]::UtcNow.AddSeconds(65)
    do {
        $manager.Refresh()
        if ($manager.HasExited) { throw 'Startup failed. See the production startup event log.' }
        $current = Get-RunState $DataRoot
        if ($current -and $current.manager.pid -eq $manager.Id -and $current.state -eq 'running') {
            & "$PSScriptRoot/status.ps1" -DataRoot $DataRoot
            return
        }
        Start-Sleep -Milliseconds 300
    } while ([DateTime]::UtcNow -lt $deadline)
    throw 'Startup did not report ready within 65 seconds. Check status and logs.'
}

if ([Diagnostics.Process]::GetCurrentProcess().SessionId -eq 0 -or ![Environment]::UserInteractive) {
    throw 'Start DEVDECK from the logged-in Windows desktop.'
}
$lock = [IO.File]::Open((Join-Path $DataRoot 'owner.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
$agentProcess = $null
$backendProcess = $null
$run = $null
$failure = $false

function Wait-Health($Process, [int]$Port, [string]$Path, [string]$Token, [int]$Seconds) {
    $deadline = [DateTime]::UtcNow.AddSeconds($Seconds)
    do {
        $Process.Refresh()
        if ($Process.HasExited) { throw 'A production component exited during startup.' }
        try {
            $reply = Invoke-Local $Port $Path $Token
            if ($reply.status -eq 'UP' -or $reply.data.status -eq 'UP') { return }
        } catch {}
        Start-Sleep -Milliseconds 350
    } while ([DateTime]::UtcNow -lt $deadline)
    throw 'A production health check timed out.'
}
function Stop-Child($Process, [int]$Port, [string]$Path, [string]$Token) {
    if (!$Process) { return }
    $Process.Refresh()
    if ($Process.HasExited) { return }
    try { $null = Invoke-Local $Port $Path $Token 'POST' } catch {}
    if (!$Process.WaitForExit(15000)) {
        # The supervisor holds the actual child Process object and verifies its identity.
        if ((Get-OwnedProcess (Get-ProcessRecord $Process)) -and !$Process.HasExited) { $Process.Kill() }
        $null = $Process.WaitForExit(5000)
    }
}

try {
    $previous = Get-RunState $DataRoot
    if ($previous -and ((Get-OwnedProcess $previous.agent) -or (Get-OwnedProcess $previous.backend))) {
        throw 'A previously supervised child is still active. Run stop.ps1 to request its authenticated shutdown.'
    }
    $certificate = Get-Content -LiteralPath (Join-Path $DataRoot 'certificate.json') -Raw | ConvertFrom-Json
    if ([DateTimeOffset]::Parse($certificate.expires) -le [DateTimeOffset]::UtcNow.AddHours(12) -or
        ($config.wifiEnabled -and $certificate.wifiAddress -ne $config.wifiAddress)) {
        throw 'Renew the certificate with setup.ps1 -Production -RenewCertificate before starting.'
    }
    $secrets = Get-ProductionSecrets $DataRoot
    $java = (Get-Command java.exe -ErrorAction Stop).Source
    $dotnet = if ($env:DEVDECK_DOTNET) { $env:DEVDECK_DOTNET } else { (Get-Command dotnet.exe -ErrorAction SilentlyContinue).Source }
    if (!$dotnet -or !((& $dotnet --list-runtimes) -match '^Microsoft.AspNetCore.App 10\.')) {
        throw 'Install the x64 ASP.NET Core Runtime 10.'
    }
    $jar = Join-Path $InstallRoot 'backend/devdeck.jar'
    $agent = Join-Path $InstallRoot 'agent/DevDeck.Agent.dll'
    if (!(Test-Path -LiteralPath $jar) -or !(Test-Path -LiteralPath $agent)) { throw 'Run start from the prepared Windows release.' }
    $ports = @($config.httpPort, $config.agentPort, $config.usbPort)
    if ($config.wifiEnabled) { $ports += $config.wifiPort }
    foreach ($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()) {
        if ($listener.Port -in $ports) { throw "Production port $($listener.Port) is already in use." }
    }
    $log = Join-Path $DataRoot 'logs'
    New-Item -ItemType Directory -Force -Path $log | Out-Null
    foreach ($name in 'agent.stdout.jsonl','agent.stderr.log','backend.stdout.log','backend.stderr.log') {
        $path = Join-Path $log $name
        if (Test-Path -LiteralPath $path) { [IO.File]::Move($path,"$path.1",$true) }
    }
    $run = @{id=[guid]::NewGuid().ToString('N'); state='starting'; manager=(Get-ProcessRecord ([Diagnostics.Process]::GetCurrentProcess()));
        httpPort=$config.httpPort; agentPort=$config.agentPort; agent=$null; backend=$null}
    $statePath = Join-Path $DataRoot 'runtime.json'
    Write-JsonAtomic $statePath $run
    $agentProcess = Start-Process $dotnet -ArgumentList ('"{0}"' -f $agent) -WorkingDirectory $DataRoot -WindowStyle Hidden -PassThru -Environment @{
        DEVDECK_AGENT_TOKEN=$secrets.agent; DEVDECK_AGENT_PORT=[string]$config.agentPort; DEVDECK_ADB_PATH=$config.adbPath
        DEVDECK_ADB_USB_PORT=[string]$config.usbPort; DEVDECK_ADB_SELECTION_FILE=(Join-Path $DataRoot "adb-device.json"); DEVDECK_TLS_KEYSTORE_PASSWORD=$null; DEVDECK_OPERATOR_TOKEN=$null; DEVDECK_DEVICE_TOKEN=$null
    } -RedirectStandardOutput (Join-Path $log 'agent.stdout.jsonl') -RedirectStandardError (Join-Path $log 'agent.stderr.log')
    $run.agent = Get-ProcessRecord $agentProcess
    Write-JsonAtomic $statePath $run
    Wait-Health $agentProcess $config.agentPort '/internal/health' $secrets.agent 15
    Write-ProductionEvent $DataRoot 'agent.health' 'ready'
    $backendEnv = @{
        SPRING_PROFILES_ACTIVE='prod'; SERVER_ADDRESS='127.0.0.1'; SERVER_PORT=[string]$config.httpPort
        DEVDECK_AGENT_PORT=[string]$config.agentPort; DEVDECK_AGENT_TOKEN=$secrets.agent
        DEVDECK_OPERATOR_TOKEN=$secrets.operator; DEVDECK_DEVICE_TOKEN=$(if ($config.web) {$secrets.browser} else {$null})
        DEVDECK_PAIRING_CODE=$null; DEVDECK_PAIRING_EXPIRES_AT=$null
        DEVDECK_NETWORK_ENABLED=$config.wifiEnabled.ToString().ToLowerInvariant()
        DEVDECK_WIFI_BIND_ADDRESS=$config.wifiAddress; DEVDECK_USB_PORT=[string]$config.usbPort; DEVDECK_WIFI_PORT=[string]$config.wifiPort
        DEVDECK_USB_TLS_ENABLED='true'; DEVDECK_TLS_KEYSTORE=(Join-Path $DataRoot 'server.p12')
        DEVDECK_TLS_KEYSTORE_PASSWORD=$secrets.tls; DEVDECK_TLS_KEYSTORE_TYPE='PKCS12'
        DEVDECK_CERTIFICATE_SHA256=$certificate.fingerprint; DEVDECK_WEB_ENABLED=$config.web.ToString().ToLowerInvariant()
        SPRING_WEB_RESOURCES_STATIC_LOCATIONS=([Uri]::new((Join-Path $InstallRoot 'web') + '\').AbsoluteUri)
        DEVDECK_BACKEND_LOG=(Join-Path $log 'backend.jsonl')
    }
    foreach ($entry in @{APPS='apps.json'; DEVICES='paired-devices.json'; SERVER_ID='server-id'; PAIRING_STATE='pairing-state';
        MACRO_STATE='macros-state.json'; PROCESSES='processes.json'; PROCESS_OWNERSHIP='process-ownership.json'; WORKSPACES='workspaces.json'; DASHBOARD='dashboard.json'}.GetEnumerator()) {
        $backendEnv["DEVDECK_$($entry.Key)_FILE"] = Join-Path $DataRoot $entry.Value
    }
    $backendProcess = Start-Process $java -ArgumentList ('-jar "{0}"' -f $jar) -WorkingDirectory $DataRoot -WindowStyle Hidden -PassThru -Environment $backendEnv -RedirectStandardOutput (Join-Path $log 'backend.stdout.log') -RedirectStandardError (Join-Path $log 'backend.stderr.log')
    $run.backend = Get-ProcessRecord $backendProcess
    Write-JsonAtomic $statePath $run
    Wait-Health $backendProcess $config.httpPort '/api/v1/health' $null 38
    Write-ProductionEvent $DataRoot 'backend.health' 'ready'
    $run.state = 'running'
    Write-JsonAtomic $statePath $run
    $stop = Join-Path $DataRoot ('stop-' + $run.id)
    $adbState = ''
    $misses = 0
    while (!(Test-Path -LiteralPath $stop)) {
        $agentProcess.Refresh(); $backendProcess.Refresh()
        if ($agentProcess.HasExited -or $backendProcess.HasExited) { throw 'A supervised component exited.' }
        foreach ($name in 'agent.stdout.jsonl','agent.stderr.log','backend.stdout.log','backend.stderr.log') {
            if ((Get-Item -LiteralPath (Join-Path $log $name)).Length -gt 16MB) { throw 'Component log limit reached.' }
        }
        try {
            $adb = Invoke-Local $config.agentPort '/internal/adb/status' $secrets.agent
            $null = Invoke-Local $config.httpPort '/api/v1/health' $null
            $misses = 0
            if ($adb.state -ne $adbState) {
                $adbState = $adb.state
                Write-ProductionEvent $DataRoot 'adb.status' ($adbState -replace '[^A-Za-z0-9_-]', '')
            }
        } catch {
            if (++$misses -ge 4) { throw 'Health checks repeatedly failed.' }
        }
        Start-Sleep -Seconds 2
    }
} catch {
    $failure = $true
    Write-ProductionEvent $DataRoot 'supervisor.failure' 'see-component-logs'
    Write-Error -ErrorAction Continue $_.Exception.Message
} finally {
    if ($run) {
        $run.state = 'stopping'
        Write-JsonAtomic (Join-Path $DataRoot 'runtime.json') $run
        try { Stop-Child $backendProcess $config.httpPort '/api/v1/local/shutdown' $secrets.operator } catch { $failure = $true }
        try { Stop-Child $agentProcess $config.agentPort '/internal/shutdown' $secrets.agent } catch { $failure = $true }
        if (!(Get-OwnedProcess $run.agent) -and !(Get-OwnedProcess $run.backend)) {
            [IO.File]::Delete((Join-Path $DataRoot 'runtime.json'))
        }
        [IO.File]::Delete((Join-Path $DataRoot ('stop-' + $run.id)))
        Write-ProductionEvent $DataRoot 'supervisor.stop' $(if ($failure) {'failure'} else {'clean'})
    }
    $lock.Dispose()
}
if ($failure) { exit 1 }
