#Requires -Version 7.4
param([Parameter(Mandatory)][string]$CandidateDirectory,[string]$EvidenceDirectory=(Join-Path $PSScriptRoot 'evidence'))
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
& "$workspace/scripts/verify-release.ps1" -CandidateDirectory $CandidateDirectory | Out-Null
$manifest=Get-Content -LiteralPath "$CandidateDirectory/release-manifest.json" -Raw|ConvertFrom-Json
$zip=@($manifest.artifacts|Where-Object name -Like '*-windows.zip');if($zip.Count -ne 1){throw 'Expected one verified portable Windows ZIP.'}
$fixture=Join-Path $workspace ('.tools/phase11-smoke-'+[guid]::NewGuid().ToString('N'))
$package=Join-Path $fixture 'application';$profile=Join-Path $fixture 'private-data'
New-Item -ItemType Directory -Path $package -Force|Out-Null
[IO.Compression.ZipFile]::ExtractToDirectory((Join-Path $CandidateDirectory $zip[0].name),$package)
foreach($line in Get-Content -LiteralPath "$package/SHA256SUMS.txt") {
    if($line -notmatch '^([0-9a-fA-F]{64})  (.+)$'){throw 'Invalid packaged checksum.'}
    $hash=$Matches[1];$relative=$Matches[2];$path=[IO.Path]::GetFullPath((Join-Path $package $relative))
    if(!$path.StartsWith($package+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase) -or (Get-FileHash -LiteralPath $path).Hash -ne $hash){throw 'Packaged bytes failed checksum verification.'}
}
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(19880,19865,19844,19843)){throw 'Smoke ports occupied; no process changed.'}}
. "$package/scripts/production-common.ps1"
& "$package/scripts/setup.ps1" -Production -DataRoot $profile|Out-Null
$config=Get-ProductionConfig $profile;$config.httpPort=19880;$config.agentPort=19865;$config.usbPort=19844;$config.wifiPort=19843;$config.wifiEnabled=$false
Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile;$started=$false;$protocol=$null
$identityBefore=[IO.File]::ReadAllText("$profile/server-id").Trim()
try {
    & "$package/scripts/start.ps1" -DataRoot $profile|Out-Null;$started=$true
    $protocolText=@{dataRoot=$profile;ownerToken=$secret.operator}|ConvertTo-Json -Compress|node "$workspace/scripts/tests/phase92-host-smoke.mjs"
    if($LASTEXITCODE -ne 0){throw 'Existing harmless production protocol smoke failed.'}
    $protocol=($protocolText|Out-String)|ConvertFrom-Json
    $web=Invoke-WebRequest 'http://127.0.0.1:19880/' -NoProxy -MaximumRedirection 0 -TimeoutSec 5
    if($web.StatusCode -ne 200 -or $web.Content -notmatch 'assets/'){throw 'Bundled web shell not served.'}
    $browser=(Invoke-Local 19880 '/api/v1/local/browser-session' $secret.operator POST).data.token
    $connection=(Invoke-Local 19880 '/api/v1/connection/status' $browser).data
    if($connection.serverVersion -ne $manifest.productVersion){throw 'Actual packaged API product version mismatch.'}
    $sbom=Get-Content -LiteralPath "$package/notices/sbom.cdx.json" -Raw|ConvertFrom-Json -Depth 100
    if($sbom.metadata.component.version -ne $manifest.productVersion){throw 'Actual packaged SBOM version mismatch.'}
    & "$package/scripts/restart.ps1" -DataRoot $profile|Out-Null
    if((Invoke-Local 19880 '/api/v1/health' '').data.status -ne 'UP'){throw 'Restarted packaged backend unhealthy.'}
    $agent=Invoke-RestMethod 'http://127.0.0.1:19865/internal/health' -Headers @{Authorization="Bearer $($secret.agent)"} -NoProxy -TimeoutSec 5
    if($agent.status -ne 'UP'){throw 'Restarted packaged Agent unhealthy.'}
    & "$package/scripts/stop.ps1" -DataRoot $profile|Out-Null;$started=$false
    $identityAfter=[IO.File]::ReadAllText("$profile/server-id").Trim()
    if(!$identityBefore -or $identityBefore -ne $identityAfter){throw 'Private profile identity was not retained.'}
    New-Item -ItemType Directory -Path $EvidenceDirectory -Force|Out-Null
    @{status='PASS';artifact=$zip[0].name;sha256=$zip[0].sha256;scope='Exact portable ZIP extracted and verified; ordinary-user loopback-only disposable profile; no device mapping/real controls';protocol=$protocol;bundledAssets='PASS';restartHealth='PASS';identityRetention='PASS';ownedShutdown='PASS';installerInstalled=$false;androidInstalled=$false;physicalWifiUsbSwitching='NOT_PERFORMED'}|ConvertTo-Json -Depth 8|Set-Content (Join-Path $EvidenceDirectory 'package-smoke.json')
    'PASS: exact ZIP checksums, packaged health/web/TLS/pending-owner-approval/revoke/SSE, restart, identity retention and owned shutdown. Installer/Android not installed.'
} finally {if($started){& "$package/scripts/stop.ps1" -DataRoot $profile|Out-Null}}
