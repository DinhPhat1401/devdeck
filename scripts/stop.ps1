#Requires -Version 7.4
param([string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$supervisorPath = Join-Path $DataRoot 'supervisor.json'
if (Test-Path -LiteralPath $supervisorPath) {
    $supervisor = Get-Content -LiteralPath $supervisorPath -Raw | ConvertFrom-Json -AsHashtable
    if ($supervisor.ticket -match '^[a-f0-9]{32}$' -and (Get-OwnedProcess $supervisor.process)) {
        [IO.File]::WriteAllText((Join-Path $DataRoot ('cancel-' + $supervisor.ticket)), '')
    }
}
$current = Get-RunState $DataRoot
if (!$current) { Write-Host 'DEVDECK is stopped.'; return }
if ($current.id -notmatch '^[a-f0-9]{32}$') { throw 'Invalid runtime state.' }
if ($current.ticket -match "^[a-f0-9]{32}$" -and (Get-OwnedProcess $current.manager)) {
    [IO.File]::WriteAllText((Join-Path $DataRoot ("cancel-" + $current.ticket)), "")
}
if (Get-OwnedProcess $current.manager) {
    $stop = Join-Path $DataRoot ('stop-' + $current.id)
    [IO.File]::WriteAllText($stop, '')
} else {
    $secrets = Get-ProductionSecrets $DataRoot
    if (Get-OwnedProcess $current.backend) {
        $null = Invoke-Local $current.httpPort '/api/v1/local/shutdown' $secrets.operator 'POST'
    }
    if (Get-OwnedProcess $current.agent) {
        $null = Invoke-Local $current.agentPort '/internal/shutdown' $secrets.agent 'POST'
    }
}
$deadline = [DateTime]::UtcNow.AddSeconds(42)
do {
    if (!(Get-OwnedProcess $supervisor.process) -and !(Get-OwnedProcess $current.manager) -and !(Get-OwnedProcess $current.backend) -and !(Get-OwnedProcess $current.agent)) {
        Write-Host 'DEVDECK stopped.'
        return
    }
    Start-Sleep -Milliseconds 350
} while ([DateTime]::UtcNow -lt $deadline)
throw 'A DEVDECK component did not exit. Check the component logs.'
