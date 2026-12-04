#Requires -Version 7.4
param([Parameter(Mandatory)][ValidateSet('Install','Remove','Enable','Disable','Status')][string]$Action,[string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$user = [Security.Principal.WindowsIdentity]::GetCurrent()
$task = 'DEVDECK-' + $user.User.Value
$tray = Join-Path $InstallRoot 'tray/DevDeck.Tray.exe'
$arguments = '--autostart --data-root "{0}"' -f $DataRoot
# Enumerate the root folder with terminating errors. A failed query must never mean "absent".
$matchingTasks = @(Get-ScheduledTask -TaskPath '\' -ErrorAction Stop | Where-Object TaskName -EQ $task)
if ($matchingTasks.Count -gt 1) { throw 'Ambiguous DEVDECK task ownership; no task was changed.' }
$existing = if ($matchingTasks.Count) { $matchingTasks[0] } else { $null }
$owned = $false
if ($existing) {
    $actions = @($existing.Actions)
    $principal = $existing.Principal
    if ($actions.Count -eq 1 -and [IO.Path]::IsPathFullyQualified([string]$actions[0].Execute)) {
        try {
            $working = [string]$actions[0].WorkingDirectory
            $owned = [StringComparer]::OrdinalIgnoreCase.Equals([IO.Path]::GetFullPath($actions[0].Execute),[IO.Path]::GetFullPath($tray)) -and
                [StringComparer]::OrdinalIgnoreCase.Equals([string]$actions[0].Arguments,$arguments) -and
                ($existing.TaskPath -eq '\') -and ($principal.UserId -eq $user.User.Value -or $principal.UserId -eq $user.Name) -and
                !$principal.GroupId -and [string]$principal.LogonType -eq 'Interactive' -and [string]$principal.RunLevel -eq 'Limited' -and
                (!$working -or ([IO.Path]::IsPathFullyQualified($working) -and [StringComparer]::OrdinalIgnoreCase.Equals([IO.Path]::GetFullPath($working),$InstallRoot)))
        } catch { $owned = $false }
    }
}
if ($existing -and !$owned -and $Action -ne 'Status') { throw 'Existing task is not owned by this DEVDECK installation/profile/user. No task was changed.' }
switch ($Action) {
    Install {
        $null = Get-ProductionConfig $DataRoot
        if (!(Test-Path -LiteralPath $tray -PathType Leaf)) { throw 'Install the production tray before enabling autostart.' }
        $runner = New-ScheduledTaskAction -Execute $tray -Argument $arguments
        $trigger = New-ScheduledTaskTrigger -AtLogOn -User $user.Name
        $principal = New-ScheduledTaskPrincipal -UserId $user.Name -LogonType Interactive -RunLevel Limited
        $options = @{RestartCount=3; RestartInterval=(New-TimeSpan -Minutes 1); MultipleInstances='IgnoreNew'
            ExecutionTimeLimit=[TimeSpan]::Zero; AllowStartIfOnBatteries=$true; DontStopIfGoingOnBatteries=$true}
        $settings = New-ScheduledTaskSettingsSet @options
        Register-ScheduledTask -TaskName $task -TaskPath '\' -Action $runner -Trigger $trigger -Principal $principal -Settings $settings -Force:([bool]$existing) | Out-Null
    }
    Remove { if($existing){Unregister-ScheduledTask -TaskName $task -TaskPath '\' -Confirm:$false} }
    Enable { if(!$existing){throw 'No owned DEVDECK task exists.'}; Enable-ScheduledTask -TaskName $task -TaskPath '\' | Out-Null }
    Disable { if(!$existing){throw 'No owned DEVDECK task exists.'}; Disable-ScheduledTask -TaskName $task -TaskPath '\' | Out-Null }
    Status { if($existing){$existing | Select-Object TaskName,State,@{Name='Owned';Expression={$owned}}} }
}
