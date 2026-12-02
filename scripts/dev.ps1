#Requires -Version 7.4
param([switch]$SmokeTest)
. "$PSScriptRoot/common.ps1"
$jar = Join-Path $Root 'backend/target/backend-0.1.0.jar'
$dll = Join-Path $Root '.tools/phase5-agent/bin/DevDeck.Agent/release/DevDeck.Agent.dll'
$vite = Join-Path $Frontend 'node_modules/vite/bin/vite.js'
foreach ($path in $jar, $dll, $vite) {
    if (!(Test-Path $path)) { throw 'Run scripts/setup.ps1 and scripts/build.ps1 first.' }
}
foreach ($port in 5173, 10000, 8765) {
    if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $port) {
        throw "Port $port is already in use."
    }
}

$token = $env:DEVDECK_AGENT_TOKEN
if (!$token) { $token = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
$browserToken = if ($SmokeTest) { $null } else { [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
$pairingCode = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(24)).TrimEnd('=').Replace('+','-').Replace('/','_')
$pairingCodeForBackend = if ($SmokeTest) { $null } else { $pairingCode }
$pairingExpiresAt = if ($SmokeTest) { $null } else { [DateTimeOffset]::UtcNow.AddMinutes(10).ToString('O') }
$processes = @()
try {
    $processes += Start-Process (Get-DotNet) -ArgumentList ('"{0}"' -f $dll) -WorkingDirectory $Root -WindowStyle Hidden -PassThru -Environment @{DEVDECK_AGENT_TOKEN=$token; DEVDECK_DEVICE_TOKEN=$null}
    $processes += Start-Process java -ArgumentList ('-jar "{0}"' -f $jar) -WorkingDirectory $Root -WindowStyle Hidden -PassThru -Environment @{DEVDECK_AGENT_TOKEN=$token; DEVDECK_DEVICE_TOKEN=$browserToken; DEVDECK_PAIRING_CODE=$pairingCodeForBackend; DEVDECK_PAIRING_EXPIRES_AT=$pairingExpiresAt}
    $processes += Start-Process node -ArgumentList ('"{0}"' -f $vite) -WorkingDirectory $Frontend -WindowStyle Hidden -PassThru -Environment @{DEVDECK_AGENT_TOKEN=$null; DEVDECK_DEVICE_TOKEN=$null}
    $deadline = [DateTime]::UtcNow.AddSeconds(60)
    do {
        if ($processes.HasExited -contains $true) { throw 'A development service exited during startup.' }
        try {
            $health = Invoke-RestMethod 'http://127.0.0.1:5173/api/v1/health' -TimeoutSec 2
            $internal = Invoke-RestMethod 'http://127.0.0.1:8765/internal/health' -Headers @{Authorization="Bearer $token"} -TimeoutSec 2
            $ready = $health.data.status -eq 'UP' -and $internal.status -eq 'UP'
        } catch { $ready = $false }
        if (!$ready) { Start-Sleep -Milliseconds 350 }
    } until ($ready -or [DateTime]::UtcNow -gt $deadline)
    if (!$ready) { throw 'Health checks timed out.' }
    Write-Host 'Ready at http://127.0.0.1:5173 (backend proxy and authenticated agent health passed)'
    if ($SmokeTest) {
        $backend = Invoke-RestMethod 'http://127.0.0.1:10000/api/v1/health'
        if ($backend.data.status -ne 'UP') { throw 'Direct backend health check failed.' }
        $listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
        foreach ($port in 5173, 10000, 8765) {
            $bound = @($listeners | Where-Object Port -eq $port)
            if ($bound.Count -ne 1 -or !$bound[0].Address.Equals([Net.IPAddress]::Loopback)) {
                throw "Port $port must listen only on 127.0.0.1."
            }
        }
        $anonymous = Invoke-WebRequest 'http://127.0.0.1:8765/internal/health' -SkipHttpErrorCheck
        if ($anonymous.StatusCode -ne 401) { throw 'Anonymous agent request was not rejected.' }
        Write-Host 'Anonymous agent request returned HTTP 401.'
    } else {
        Write-Host "Browser device token (session only): $browserToken"
        Write-Host "Android one-time pairing code (valid for 10 minutes): $pairingCode"
        Write-Host 'Do not share or record these session credentials.'
        Write-Host 'Press Ctrl+C to stop all three services.'
        while ($processes.HasExited -notcontains $true) { Start-Sleep -Seconds 1 }
        throw 'A development service exited.'
    }
} finally {
    foreach ($process in $processes) {
        if (!$process.HasExited) { $process.Kill($true); $process.WaitForExit() }
        $process.Dispose()
    }
}
