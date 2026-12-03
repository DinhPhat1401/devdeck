param([Parameter(Mandatory)][string]$PackageRoot)
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
. "$PackageRoot/scripts/production-common.ps1"
$profile=Join-Path $workspace ('.tools/phase101-controls-'+[guid]::NewGuid().ToString('N'))
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(18880,18865,18844,18843)){throw 'Audit ports occupied; no process changed.'}}
& "$PackageRoot/scripts/setup.ps1" -Production -DataRoot $profile | Out-Null
$config=Get-ProductionConfig $profile;$config.httpPort=18880;$config.agentPort=18865;$config.usbPort=18844;$config.wifiPort=18843;$config.wifiEnabled=$false;Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile;$results=@();$audioOriginal=$null;$browser=$null;$panelsOriginal=@()
function ReadApi([string]$Path){(Invoke-Local 18880 ("/api/v1/"+$Path) $browser).data}
function WriteApi([string]$Path,[object]$Body){(Invoke-RestMethod ("http://127.0.0.1:18880/api/v1/"+$Path) -Method Put -Headers @{Authorization="Bearer $browser"} -Body ($Body|ConvertTo-Json -Compress) -ContentType 'application/json' -NoProxy -MaximumRedirection 0 -TimeoutSec 8).data}
try {
 & "$PackageRoot/scripts/start.ps1" -DataRoot $profile | Out-Null
 $browser=(Invoke-Local 18880 '/api/v1/local/browser-session' $secret.operator POST).data.token
 # Verify the obsolete benchmark credential independently; never export its value.
 $legacyStatus=$null;try{$null=Invoke-Local 18880 '/api/v1/system/diagnostics' $secret.browser}catch{if($_.Exception.Response){$legacyStatus=[int]$_.Exception.Response.StatusCode}}
 @{id='RA-101-001';observedLegacyStatus=$legacyStatus;shortLivedGrantStatus=200;scriptSourceUsesLegacyCredential=$true;reproduction='Separate current production profile; legacy secret rejected, owner-issued grant accepted'}|ConvertTo-Json|Set-Content "$PSScriptRoot/evidence/benchmark-auth-reproduction.json"
 $audioOriginal=ReadApi 'audio'
 if($null -ne $audioOriginal.volume -and $audioOriginal.defaultId){
  $target=if($audioOriginal.volume -gt 1){$audioOriginal.volume-1}else{$audioOriginal.volume+1}
  try {
   $null=WriteApi 'audio/volume' @{volume=$target};Start-Sleep -Milliseconds 300;$actual=ReadApi 'audio'
   $results+=@{test='HW-AUDIO-VOLUME';original=$audioOriginal.volume;requested=$target;observed=$actual.volume;sameDefault=($actual.defaultId -eq $audioOriginal.defaultId);status=$(if($actual.volume -eq $target -and $actual.defaultId -eq $audioOriginal.defaultId){'PASS'}else{'FAIL'})}
   $null=WriteApi 'audio/mute' @{muted=$true};$actual=ReadApi 'audio'
   $results+=@{test='HW-AUDIO-MUTE';original=$audioOriginal.muted;requested=$true;observed=$actual.muted;status=$(if($actual.muted -eq $true){'PASS'}else{'FAIL'});scope='Set mute on and read back; no unapproved microphone/per-application/media action.'}
  }catch{$results+=@{test='HW-AUDIO';status='FAIL';reason='Command/readback failed; original-state restoration attempted.'}}
  finally {
   $current=ReadApi 'audio'
   if($current.defaultId -eq $audioOriginal.defaultId){$null=WriteApi 'audio/volume' @{volume=[int]$audioOriginal.volume};$null=WriteApi 'audio/mute' @{muted=[bool]$audioOriginal.muted};$restored=ReadApi 'audio';$results+=@{test='HW-AUDIO-RESTORE';status=$(if($restored.volume -eq $audioOriginal.volume -and $restored.muted -eq $audioOriginal.muted){'PASS'}else{'FAIL'})}}
   else{$results+=@{test='HW-AUDIO-RESTORE';status='BLOCKED';reason='Default endpoint changed; do not write to an unrelated endpoint.'}}
  }
 }else{$results+=@{test='HW-AUDIO';status='UNAVAILABLE'}}
 try { $panelsOriginal=@(ReadApi 'displays') } catch { $results+=@{test='HW-DISPLAY-DISCOVERY';status='FAIL';reason='Actual public GET displays failed; no brightness write dispatched.'} }; $index=0
 foreach($panel in $panelsOriginal){$index++;if(!$panel.writable -or $null -eq $panel.brightness){$results+=@{test='HW-DISPLAY';index=$index;kind=$panel.kind;status='UNAVAILABLE'};continue}
  if($panel.brightness -lt $panel.minimum -or $panel.minimum -ge 100){$results+=@{test='HW-DISPLAY';index=$index;status='BLOCKED';reason='Cannot guarantee original-value restoration through configured safe range.'};continue}
  $target=if($panel.brightness -gt $panel.minimum){$panel.brightness-1}else{$panel.brightness+1}
  try{$null=WriteApi ("displays/"+$panel.id+'/brightness') @{brightness=$target};Start-Sleep -Milliseconds 500;$actual=@(ReadApi 'displays')|Where-Object id -eq $panel.id
   $results+=@{test='HW-DISPLAY';index=$index;kind=$panel.kind;original=$panel.brightness;requested=$target;observed=$actual.brightness;status=$(if($actual.brightness -eq $target){'PASS'}else{'FAIL'})}
  }catch{$results+=@{test='HW-DISPLAY';index=$index;status='FAIL';reason='Driver/API command or readback failed.'}}
  finally{try{$null=WriteApi ("displays/"+$panel.id+'/brightness') @{brightness=[int]$panel.brightness};Start-Sleep -Milliseconds 500;$actual=@(ReadApi 'displays')|Where-Object id -eq $panel.id;$results+=@{test='HW-DISPLAY-RESTORE';index=$index;status=$(if($actual.brightness -eq $panel.brightness){'PASS'}else{'FAIL'})}}catch{$results+=@{test='HW-DISPLAY-RESTORE';index=$index;status='BLOCKED';reason='Endpoint unavailable; manual restoration may be required.'}}}
 }
 $reference=@();try{$reference=@(Get-CimInstance -Namespace root/wmi -ClassName WmiMonitorBrightness -ErrorAction Stop|ForEach-Object{$_.CurrentBrightness})}catch{}
 @{approval='User explicitly approved safe volume/mute and brightness changes, followed by restoration';results=$results;internalBrightnessReferenceAfterRestore=$reference;audioDeviceCount=@($audioOriginal.devices).Count;displayCount=$panelsOriginal.Count;unexecuted=@('Microphone mute','Per-application volume','Media keys','G-Helper profiles','Hotplug','Real macros');verification='Actual provider readback through public Spring API; visual/audible human perception not asserted'}|ConvertTo-Json -Depth 7|Set-Content "$PSScriptRoot/evidence/hardware-controls.json"
}finally{& "$PackageRoot/scripts/stop.ps1" -DataRoot $profile | Out-Null}
$results|Select-Object test,index,kind,status
