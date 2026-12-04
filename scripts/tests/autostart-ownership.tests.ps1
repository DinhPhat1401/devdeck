#Requires -Version 7.4
# Task Scheduler is entirely mocked, including enumeration. No actual tasks are changed.
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $root ('.tools/task-ownership-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$fixture/scripts","$fixture/tray","$fixture/data" -Force|Out-Null
Copy-Item "$root/scripts/autostart.ps1","$root/scripts/production-common.ps1" "$fixture/scripts"
Copy-Item "$root/config/production.example.json" "$fixture/data/production.json"
[IO.File]::WriteAllText("$fixture/tray/DevDeck.Tray.exe",'')
$user=[Security.Principal.WindowsIdentity]::GetCurrent()
$expectedDataRoot=[IO.Path]::GetFullPath("$fixture/data")
function OwnedTask {
    [pscustomobject]@{TaskName=('DEVDECK-'+$user.User.Value);TaskPath='\';State='Ready';
        Actions=@([pscustomobject]@{Execute="$fixture/tray/DevDeck.Tray.exe";Arguments=('--autostart --data-root "{0}"' -f $expectedDataRoot);WorkingDirectory=''});
        Principal=[pscustomobject]@{UserId=$user.User.Value;GroupId='';LogonType='Interactive';RunLevel='Limited'}}
}
function Get-ScheduledTask {param($TaskPath,$ErrorAction) if($TaskPath -ne '\'){throw 'Unexpected task folder'};if($global:taskQueryFailure){throw 'Mock query failure'};$global:taskFixture}
function Register-ScheduledTask {param($TaskName,$TaskPath,$Action,$Trigger,$Principal,$Settings,[switch]$Force) $global:taskMutations+=@{operation='Install';force=[bool]$Force}}
function Unregister-ScheduledTask {param($TaskName,$TaskPath,$Confirm) $global:taskMutations+=@{operation='Remove'}}
function Enable-ScheduledTask {param($TaskName,$TaskPath) $global:taskMutations+=@{operation='Enable'}}
function Disable-ScheduledTask {param($TaskName,$TaskPath) $global:taskMutations+=@{operation='Disable'}}
function New-ScheduledTaskAction {param($Execute,$Argument) 'action'}
function New-ScheduledTaskTrigger {param([switch]$AtLogOn,$User) 'trigger'}
function New-ScheduledTaskPrincipal {param($UserId,$LogonType,$RunLevel) 'principal'}
function New-ScheduledTaskSettingsSet {param($RestartCount,$RestartInterval,$MultipleInstances,$ExecutionTimeLimit,$AllowStartIfOnBatteries,$DontStopIfGoingOnBatteries) 'settings'}
function RunAction($action){& "$fixture/scripts/autostart.ps1" -Action $action -DataRoot "$fixture/data"}
$rejected=0
try {
    $global:taskQueryFailure=$false
    foreach($scenario in @('foreign-exe','foreign-args','foreign-principal','multiple-actions','highest','password-logon','relative-exe','foreign-working','group','wrong-folder')) {
        foreach($action in @('Install','Remove','Enable','Disable')) {
            $task=OwnedTask
            switch($scenario) {
                'foreign-exe' {$task.Actions[0].Execute='C:\unrelated\program.exe'}
                'foreign-args' {$task.Actions[0].Arguments='--autostart --data-root "C:\unrelated\profile"'}
                'foreign-principal' {$task.Principal.UserId='S-1-5-18'}
                'multiple-actions' {$task.Actions+=@($task.Actions[0])}
                'highest' {$task.Principal.RunLevel='Highest'}
                'password-logon' {$task.Principal.LogonType='Password'}
                'relative-exe' {$task.Actions[0].Execute='DevDeck.Tray.exe'}
                'foreign-working' {$task.Actions[0].WorkingDirectory='C:\unrelated'}
                'group' {$task.Principal.GroupId='S-1-5-32-544'}
                'wrong-folder' {$task.TaskPath='\Other\'}
            }
            $global:taskFixture=@($task);$global:taskMutations=@();$failed=$false
            try{RunAction $action|Out-Null}catch{$failed=$true}
            if(!$failed -or $global:taskMutations.Count){throw "Unowned task was mutated: $scenario/$action"}
            $rejected++
        }
    }
    foreach($action in @('Install','Remove','Enable','Disable')) {
        $global:taskFixture=@(OwnedTask);$global:taskMutations=@();RunAction $action|Out-Null
        if($global:taskMutations.Count -ne 1 -or $global:taskMutations[0].operation -ne $action){throw 'Owned task mutation failed'}
    }
    $global:taskFixture=@();$global:taskMutations=@();RunAction Install|Out-Null
    if($global:taskMutations.Count -ne 1 -or $global:taskMutations[0].force){throw 'Absent task registration must not force replacement'}
    $global:taskMutations=@();RunAction Remove|Out-Null
    if($global:taskMutations.Count){throw 'Absent removal must be a no-op'}
    $global:taskQueryFailure=$true;$global:taskMutations=@();$failed=$false
    try{RunAction Install|Out-Null}catch{$failed=$true}
    if(!$failed -or $global:taskMutations.Count){throw 'Scheduler query failure did not fail closed'}
    "PASS: $rejected foreign/ambiguous task mutations rejected; owned/absent/query-failure cases pass. Actual tasks unchanged."
} finally {
    $absolute=[IO.Path]::GetFullPath($fixture);$allowed=[IO.Path]::GetFullPath("$root/.tools")+[IO.Path]::DirectorySeparatorChar
    if(!$absolute.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe fixture cleanup'}
    Remove-Item -LiteralPath $absolute -Recurse -Force
}
