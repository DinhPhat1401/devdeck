#Requires -Version 7.4
param([string]$Destination)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$release=Get-Content -LiteralPath "$root/config/release.json" -Raw|ConvertFrom-Json
$evidence=if($release.dependencyEvidenceDirectory){Join-Path $root $release.dependencyEvidenceDirectory}else{Join-Path $root 'audit/phase10/dependencies'}
$inventory=Get-Content -LiteralPath "$evidence/inventory.json" -Raw|ConvertFrom-Json
[xml]$pom=Get-Content -LiteralPath "$root/backend/pom.xml" -Raw
foreach($entry in @(@{name='com.fasterxml.jackson.core:jackson-databind';version=$pom.project.properties.'jackson-bom.version'},@{name='org.apache.tomcat.embed:tomcat-embed-core';version=$pom.project.properties.'tomcat.version'},@{name='org.apache.logging.log4j:log4j-api';version=$pom.project.properties.'log4j2.version'})) {
    if($entry.version -and !@($inventory.components|Where-Object {$_.name -eq $entry.name -and $_.version -eq $entry.version}).Count){throw 'Dependency notices/inventory do not match configured security patch versions. Regenerate evidence before packaging.'}
}
$target=if($Destination){$Destination}else{Join-Path $root 'frontend/public/notices'}
New-Item -ItemType Directory -Force -Path $target | Out-Null
Copy-Item -LiteralPath "$root/THIRD_PARTY_NOTICES.md" -Destination $target
Get-ChildItem -LiteralPath $evidence | Copy-Item -Destination $target -Recurse -Force
$version=$release.version
$sbom=Get-Content -LiteralPath "$target/sbom.cdx.json" -Raw|ConvertFrom-Json -Depth 100
$sbom.metadata.component.version=$version
$sbom|ConvertTo-Json -Depth 100|Set-Content -LiteralPath "$target/sbom.cdx.json"
