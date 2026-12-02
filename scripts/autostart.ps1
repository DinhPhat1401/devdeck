#Requires -Version 7.4
param([Parameter(Mandatory)][ValidateSet('Install','Remove','Enable','Disable','Status')][string]$Action,[string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$user = [Security.Principal.WindowsIdentity]::GetCurrent()
$task = 'DEVDECK-' + $user.User.Value
switch ($Action) {
    Install {
        $null = Get-ProductionConfig $DataRoot
        $tray = Join-Path $InstallRoot 'tray/DevDeck.Tray.exe'
        if (!(Test-Path -LiteralPath $tray -PathType Leaf)) { throw 'Install the production tray before enabling autostart.' }
        $runner = New-ScheduledTaskAction -Execute $tray -Argument ('--autostart --data-root "{0}"' -f $DataRoot)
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
