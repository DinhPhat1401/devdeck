#Requires -Version 7.4
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
. "$workspace/scripts/production-common.ps1"
$root=Join-Path $workspace ('.tools/migration-test-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $root | Out-Null
$config=Get-Content "$workspace/config/production.example.json" -Raw | ConvertFrom-Json -AsHashtable
$config.version=1; $config.ownerExtension=@{preserved='yes'}
Write-JsonAtomic "$root/production.json" $config
$original=[IO.File]::ReadAllText("$root/production.json")
foreach($name in @('server-id','secrets.dpapi.json','dashboard.json','macro-state.json','workspaces.json')) { [IO.File]::WriteAllText("$root/$name",'private-test-marker-'+$name) }
$before=@{}; Get-ChildItem $root -File | Where-Object Name -ne 'production.json' | ForEach-Object { $before[$_.Name]=(Get-FileHash $_.FullName).Hash }
Update-ProductionSchema $root
$after=Get-ProductionConfig $root
if($after.version -ne 2 -or $after.ownerExtension.preserved -ne 'yes') { throw 'Migration dropped settings' }
$backups=@(Get-ChildItem "$root/backups" -File)
if($backups.Count -ne 1 -or [IO.File]::ReadAllText($backups[0].FullName) -ne $original) { throw 'Original backup missing' }
foreach($name in $before.Keys) { if((Get-FileHash "$root/$name").Hash -ne $before[$name]) { throw 'Migration changed private state' } }
Update-ProductionSchema $root
if(@(Get-ChildItem "$root/backups" -File).Count -ne 1) { throw 'Migration not idempotent' }
$after.version=999; Write-JsonAtomic "$root/production.json" $after
$invalid=(Get-FileHash "$root/production.json").Hash; $rejected=$false
try { Update-ProductionSchema $root } catch { $rejected=$true }
if(!$rejected -or (Get-FileHash "$root/production.json").Hash -ne $invalid) { throw 'Invalid migration must preserve input' }
'PASS: migration backup, preservation of private state and unknown fields, idempotence, unsupported schema rejection without replacement.'
