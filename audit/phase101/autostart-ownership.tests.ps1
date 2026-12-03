# Audit reproduction only: mocked Task Scheduler, never modifies actual Windows tasks.
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$script=Join-Path $root 'scripts/autostart.ps1'
$global:auditForeignTaskRemoval=$false
$global:auditTaskInspected=$false
function Get-ScheduledTask { param($TaskName,$ErrorAction) $global:auditTaskInspected=$true; [pscustomobject]@{Actions=@([pscustomobject]@{Execute='unrelated-program.exe';Arguments=''});TaskName=$TaskName} }
function Unregister-ScheduledTask { param($TaskName,$Confirm) $global:auditForeignTaskRemoval=$true }
& $script -Action Remove -DataRoot (Join-Path $root '.tools/phase101-task-mock')
$result=@{id='RA-101-002';scenario='Existing reserved-name task has a foreign action';taskInspected=$global:auditTaskInspected;removalRequested=$global:auditForeignTaskRemoval;actualWindowsTasksChanged=$false;findingConfirmed=($global:auditForeignTaskRemoval -and !$global:auditTaskInspected)}
$result|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'evidence/autostart-ownership.json')
$result|ConvertTo-Json -Compress
