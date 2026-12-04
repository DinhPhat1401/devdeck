#Requires -Version 7.4
param([switch]$SkipAndroid,[switch]$ReuseVerifiedBuild)
. "$PSScriptRoot/common.ps1"
& "$PSScriptRoot/check-release-version.ps1"
$version = (Get-Content -LiteralPath "$Root/config/release.json" -Raw | ConvertFrom-Json).version
& "$PSScriptRoot/prepare-notices.ps1"
$agentArtifacts = Join-Path $Root '.tools/phase10-agent'
$dotnet = Get-DotNet
if (!$ReuseVerifiedBuild) {
    Invoke-Checked 'npm.cmd' @('--prefix',$Frontend,'ci')
    Invoke-Checked 'npm.cmd' @('--prefix',$Frontend,'run','lint')
    Invoke-Checked 'npm.cmd' @('--prefix',$Frontend,'test')
    Invoke-Checked 'npm.cmd' @('--prefix',$Frontend,'run','e2e','--','--workers=1')
    Invoke-Checked (Get-Maven) @('-ntp','-f',"$Root/backend/pom.xml",'clean','verify')
    Invoke-Checked $dotnet @('test',$AgentProject,'-c','Release','--artifacts-path',$agentArtifacts,'-m:1')
    & "$PSScriptRoot/tests/lifecycle.tests.ps1"
    & "$PSScriptRoot/tests/autostart-ownership.tests.ps1"
    & "$PSScriptRoot/tests/benchmark-auth.tests.ps1"
    & "$PSScriptRoot/tests/notice-evidence.tests.ps1"
    & "$PSScriptRoot/tests/identity.tests.ps1"
    & "$PSScriptRoot/tests/migration.tests.ps1"
    & "$PSScriptRoot/tests/uninstall.tests.ps1"
}
$release = Join-Path $Root 'dist/windows'
$stage = Join-Path $release ("DEVDECK-$version-" + [guid]::NewGuid().ToString('N'))
foreach ($folder in 'backend','web','agent','tray','config','scripts','docs') {
    New-Item -ItemType Directory -Force -Path (Join-Path $stage $folder) | Out-Null
}
Invoke-Checked $dotnet @('publish',(Join-Path $Root 'windows-agent/src/DevDeck.Agent/DevDeck.Agent.csproj'),'-c','Release',
    '--artifacts-path',$agentArtifacts,'-r','win-x64','--self-contained','false','-p:ContinuousIntegrationBuild=true','-p:DebugType=None','-p:DebugSymbols=false','-p:UseAppHost=true',
    '-o',(Join-Path $stage 'agent'))
Invoke-Checked $dotnet @('publish',(Join-Path $Root 'windows-agent/src/DevDeck.Tray/DevDeck.Tray.csproj'),'-c','Release',
    '--artifacts-path',$agentArtifacts,'-r','win-x64','--self-contained','false','-p:ContinuousIntegrationBuild=true','-p:DebugType=None','-p:DebugSymbols=false','-o',(Join-Path $stage 'tray'))
if (Test-Path -LiteralPath (Join-Path $Root 'SOURCE_MANIFEST.json')) { Copy-Item -LiteralPath (Join-Path $Root 'SOURCE_MANIFEST.json') -Destination $stage }
Copy-Item -LiteralPath (Join-Path $Root 'backend/target/backend.jar') -Destination (Join-Path $stage 'backend/devdeck.jar')
Get-ChildItem -LiteralPath (Join-Path $Frontend 'dist') | Copy-Item -Recurse -Destination (Join-Path $stage 'web')
Get-ChildItem -LiteralPath (Join-Path $Root 'config') -Filter '*.example.json' | Copy-Item -Destination (Join-Path $stage 'config')
Get-ChildItem -LiteralPath (Join-Path $Root 'docs') | Copy-Item -Recurse -Destination (Join-Path $stage 'docs')
foreach ($name in 'README.md','THIRD_PARTY_NOTICES.md','CHANGELOG.md','SECURITY.md','RELEASE_NOTES.md') { Copy-Item -LiteralPath (Join-Path $Root $name) -Destination $stage }
Copy-Item -LiteralPath "$Root/config/release.json" -Destination (Join-Path $stage 'config')
Copy-Item -LiteralPath (Join-Path $Root 'config/runtime-dependencies.json') -Destination (Join-Path $stage 'config')
& "$PSScriptRoot/prepare-notices.ps1" -Destination (Join-Path $stage 'notices')
foreach ($name in 'setup','start','stop','restart','status','production-common','connect-usb','check-usb','disconnect-usb',
    'remove-user-data','adb-common','get-cert-fingerprint','autostart','diagnostics','monitor','benchmark-host') {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot "$name.ps1") -Destination (Join-Path $stage 'scripts')
}
$files = Get-ChildItem -LiteralPath $stage -File -Recurse | Sort-Object FullName
$manifest = foreach ($file in $files) {
    $relative = [IO.Path]::GetRelativePath($stage,$file.FullName).Replace('\','/')
    '{0}  {1}' -f (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant(),$relative
}
[IO.File]::WriteAllLines((Join-Path $stage 'SHA256SUMS.txt'),[string[]]$manifest,[Text.UTF8Encoding]::new($false))
$zip = Join-Path $release "DEVDECK-$version-windows.zip"
$temp = "$zip.$([guid]::NewGuid().ToString('N')).tmp"
try {
    $archive = [IO.Compression.ZipFile]::Open($temp,[IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($file in Get-ChildItem -LiteralPath $stage -File -Recurse | Sort-Object FullName) {
            $entry = $archive.CreateEntry([IO.Path]::GetRelativePath($stage,$file.FullName).Replace('\','/'),
                [IO.Compression.CompressionLevel]::Optimal)
            $entry.LastWriteTime = [DateTimeOffset]::new(2020,1,1,0,0,0,[TimeSpan]::Zero)
            $source = [IO.File]::OpenRead($file.FullName)
            try {
                $target = $entry.Open()
                try { $source.CopyTo($target) } finally { $target.Dispose() }
            } finally { $source.Dispose() }
        }
    } finally { $archive.Dispose() }
    [IO.File]::Move($temp,$zip,$true)
} finally { if ([IO.File]::Exists($temp)) { [IO.File]::Delete($temp) } }
Write-Host "Windows package: $zip"
Get-FileHash -LiteralPath $zip
if (!$SkipAndroid) { & "$PSScriptRoot/build-android.ps1" -UseExistingWeb }
