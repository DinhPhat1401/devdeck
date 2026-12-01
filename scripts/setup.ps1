. "$PSScriptRoot/common.ps1"
$maven = Get-Maven
$dotnet = Get-DotNet
Invoke-Checked $maven @('-v')
if (-not ((& $dotnet --list-sdks) -match '^10\.')) { throw 'Install the .NET 10 SDK.' }
Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'ci')
Invoke-Checked $dotnet @('restore', $AgentProject)
Invoke-Checked $maven @('-ntp', '-f', "$Root/backend/pom.xml", 'test-compile')
