#Requires -Version 7.4
param([Parameter(Mandatory)][ValidateSet('Install','Remove','Enable','Disable','Status')][string]$Action,[string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$user = [Security.Principal.WindowsIdentity]::GetCurrent()
$task = 'DEVDECK-' + $user.User.Value
switch ($Action) {
    Install {
        $null = Get-ProductionConfig $DataRoot
        $script = Join-Path $PSScriptRoot 'start.ps1'
        $runner = New-ScheduledTaskAction -Execute (Join-Path $PSHOME 'pwsh.exe') -Argument ('-NoProfile -NonInteractive -WindowStyle Hidden -File "{0}" -Foreground -DataRoot "{1}"' -f $script,$DataRoot)
        $trigger = New-ScheduledTaskTrigger -AtLogOn -User $user.Name
        $principal = New-ScheduledTaskPrincipal -UserId $user.Name -LogonType Interactive -RunLevel Limited
        $options = @{RestartCount=3; RestartInterval=(New-TimeSpan -Minutes 1); MultipleInstances='IgnoreNew'
            ExecutionTimeLimit=[TimeSpan]::Zero; AllowStartIfOnBatteries=$true; DontStopIfGoingOnBatteries=$true}
        $settings = New-ScheduledTaskSettingsSet @options
        Register-ScheduledTask -TaskName $task -Action $runner -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
    }
    Remove { Unregister-ScheduledTask -TaskName $task -Confirm:$false }
    Enable { Enable-ScheduledTask -TaskName $task | Out-Null }
    Disable { Disable-ScheduledTask -TaskName $task | Out-Null }
    Status { Get-ScheduledTask -TaskName $task -ErrorAction SilentlyContinue | Select-Object TaskName,State }
}
