#Requires -Version 7.4
# Disposable script dependency mocks, no product processes, hardware reads or real sleeps.
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $root ('.tools/benchmark-auth-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $fixture -Force|Out-Null
Copy-Item "$root/scripts/benchmark-host.ps1" $fixture
@'
function Get-ProductionRoot($Path){$Path}
function Get-RunState($Path){@{httpPort=19880;backend='backend';agent='agent'}}
function Get-OwnedProcess($Record){[pscustomobject]@{Threads=@();Id=123;StartTime=[DateTime]::UtcNow}}
function Get-ProductionSecrets($Path){@{operator='owner-fixture';browser='legacy-forbidden'}}
function Start-Sleep {param($Seconds)}
function Invoke-Local($Port,$Path,$Token,$Method){
 if($Token -eq 'legacy-forbidden'){throw 'Legacy credential was used'}
 if($Path -eq '/api/v1/local/monitor'){return @{data=@{preference='PAUSED'}}}
 if($Path -like '/api/v1/local/monitor?*'){if($Path.EndsWith('PAUSED')){$global:benchmarkRestored++};return @{data=@{}}}
 if($Path -eq '/api/v1/local/browser-session'){
  if($Token -ne 'owner-fixture' -or $Method -ne 'POST'){throw 'Grant must use owner POST'}
  $global:benchmarkGrants++
  return @{data=@{token=if($global:invalidBenchmarkGrant){''}else{'fixture-browser-'+$global:benchmarkGrants};expiresAt=[DateTimeOffset]::UtcNow.AddSeconds($global:benchmarkTtl).ToString('O')}}
 }
 if($Path -eq '/api/v1/system/diagnostics'){
  if($Token -notlike 'fixture-browser-*'){throw 'No scoped grant'}
  $global:benchmarkReads++
  if($global:benchmarkFailRead -and $global:benchmarkReads -eq 2){throw 'Mock diagnostics failure'}
  return @{data=@{heapUsedBytes=1;heapCommittedBytes=2;garbageCollections=0;samples=1;agent=@{power=$null}}}
 }
 throw 'Unexpected fixture route'
}
'@|Set-Content "$fixture/production-common.ps1"
'param($DataRoot,$SampleSeconds); ''{"backend":null,"agent":null}'''|Set-Content "$fixture/diagnostics.ps1"
foreach($scenario in @('reuse','renew','invalid','failure')) {
    $global:benchmarkGrants=0;$global:benchmarkReads=0;$global:benchmarkRestored=0
    $global:benchmarkTtl=if($scenario -eq 'renew'){1}else{300}
    $global:invalidBenchmarkGrant=$scenario -eq 'invalid';$global:benchmarkFailRead=$scenario -eq 'failure'
    $failed=$false;$result=$null
    try{$result=& "$fixture/benchmark-host.ps1" -DataRoot $fixture -Seconds 5 -Samples 2}catch{$failed=$true}
    if($global:benchmarkRestored -ne 1){throw 'Original preference was not restored'}
    if($scenario -in @('invalid','failure')){if(!$failed){throw 'Invalid/failing diagnostics unexpectedly succeeded'}}
    elseif($failed -or $global:benchmarkReads -ne 6 -or ($result -join '') -match 'fixture-browser|owner-fixture|legacy-forbidden'){throw 'Valid benchmark grant/read/export regression'}
    if($scenario -eq 'reuse' -and $global:benchmarkGrants -ne 1){throw 'Unnecessary grant creation'}
    if($scenario -eq 'renew' -and $global:benchmarkGrants -ne 6){throw 'Expiring grants were reused'}
}
'PASS: owner-issued grant, reuse/expiry renewal, invalid/failure rejection, no credential export and preference restoration.'
