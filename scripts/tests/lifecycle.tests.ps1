#Requires -Version 7.4
# Isolated command mocks: never registers a task or starts product processes.
$ErrorActionPreference = 'Stop'
$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$testRoot = Join-Path $root ('.tools/lifecycle-regression-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$testRoot/scripts","$testRoot/tray","$testRoot/data" -Force | Out-Null
try {
    Copy-Item "$root/scripts/autostart.ps1","$root/scripts/production-common.ps1" "$testRoot/scripts"
    [IO.File]::WriteAllText("$testRoot/tray/DevDeck.Tray.exe", '')
    Copy-Item "$root/config/production.example.json" "$testRoot/data/production.json"
    $global:devdeckLifecycleCapture = @{}
    function Get-ScheduledTask { param($TaskPath,$ErrorAction) @() }
    function New-ScheduledTaskAction { param($Execute,$Argument) $global:devdeckLifecycleCapture.action=@{Execute=$Execute;Argument=$Argument}; return 'action' }
    function New-ScheduledTaskTrigger { param([switch]$AtLogOn,$User) return 'trigger' }
    function New-ScheduledTaskPrincipal { param($UserId,$LogonType,$RunLevel) $global:devdeckLifecycleCapture.principal=@{LogonType=$LogonType;RunLevel=$RunLevel}; return 'principal' }
    function New-ScheduledTaskSettingsSet { param($RestartCount,$RestartInterval,$MultipleInstances,$ExecutionTimeLimit,$AllowStartIfOnBatteries,$DontStopIfGoingOnBatteries) $global:devdeckLifecycleCapture.retries=$RestartCount; return 'settings' }
    function Register-ScheduledTask { param($TaskName,$TaskPath,$Action,$Trigger,$Principal,$Settings,[switch]$Force) $global:devdeckLifecycleCapture.registered=$true }
    & "$testRoot/scripts/autostart.ps1" -Action Install -DataRoot "$testRoot/data"
    if (!$global:devdeckLifecycleCapture.registered -or [IO.Path]::GetFullPath($global:devdeckLifecycleCapture.action.Execute) -ne [IO.Path]::GetFullPath("$testRoot/tray/DevDeck.Tray.exe") -or
        $global:devdeckLifecycleCapture.action.Argument -notmatch '^--autostart --data-root "' -or
        $global:devdeckLifecycleCapture.principal.LogonType -ne 'Interactive' -or $global:devdeckLifecycleCapture.principal.RunLevel -ne 'Limited' -or
        $global:devdeckLifecycleCapture.retries -ne 3) { throw 'Autostart contract regression failed.' }
    $tokens=$null; $errors=$null
    [void][Management.Automation.Language.Parser]::ParseFile("$root/scripts/start.ps1",[ref]$tokens,[ref]$errors)
    if ($errors.Count) { throw 'Supervisor PowerShell syntax is invalid.' }
    $text=[IO.File]::ReadAllText("$root/scripts/start.ps1")
    if ($text -match 'Read-Host' -or $text -notmatch 'Write-RunState \$statePath \$run') { throw 'Background supervisor must remain noninteractive and publish freshness.' }
    'PASS: interactive tray autostart, bounded task retries, supervisor syntax and noninteractive heartbeat contracts.'
} finally {
    $resolved=[IO.Path]::GetFullPath($testRoot)
    $allowed=[IO.Path]::GetFullPath((Join-Path $root '.tools')) + [IO.Path]::DirectorySeparatorChar
    if (!$resolved.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)) { throw 'Refusing cleanup outside audit workspace.' }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
