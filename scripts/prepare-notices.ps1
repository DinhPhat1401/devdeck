#Requires -Version 7.4
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$target=Join-Path $root 'frontend/public/notices'
New-Item -ItemType Directory -Force -Path $target | Out-Null
Copy-Item -LiteralPath "$root/THIRD_PARTY_NOTICES.md" -Destination $target
Get-ChildItem -LiteralPath "$root/audit/phase10/dependencies" | Copy-Item -Destination $target -Recurse -Force
