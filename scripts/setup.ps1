#Requires -Version 7.4
param([switch]$Production, [string]$DataRoot, [switch]$RenewCertificate)
if (!$Production) {
    if ($RenewCertificate) { throw 'Use -Production with -RenewCertificate.' }
    . "$PSScriptRoot/common.ps1"
    $maven = Get-Maven
    $dotnet = Get-DotNet
    Invoke-Checked $maven @('-v')
    if (-not ((& $dotnet --list-sdks) -match '^10\.')) { throw 'Install the .NET 10 SDK.' }
    Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'ci')
    Invoke-Checked $dotnet @('restore', $AgentProject)
    Invoke-Checked $maven @('-ntp', '-f', "$Root/backend/pom.xml", 'test-compile')
    return
}
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
New-Item -ItemType Directory -Force -Path $DataRoot | Out-Null
# Protect inherited runtime files with the current interactive user and SYSTEM only.
if (!$IsWindows) { throw 'Production setup requires Windows DPAPI and NTFS ACLs.' }
$sid = [Security.Principal.WindowsIdentity]::GetCurrent().User
$directory = [IO.DirectoryInfo]::new($DataRoot)
# Read and persist only the DACL. Replacing unrelated owner/audit sections can require elevated privileges.
$acl = [IO.FileSystemAclExtensions]::GetAccessControl($directory, [Security.AccessControl.AccessControlSections]::Access)
$acl.SetAccessRuleProtection($true, $false)
foreach ($existing in @($acl.GetAccessRules($true, $false, [Security.Principal.SecurityIdentifier]))) {
    [void]$acl.RemoveAccessRuleSpecific($existing)
}
foreach ($principal in @($sid, [Security.Principal.SecurityIdentifier]::new('S-1-5-18'))) {
    $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new($principal, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow'))
}
[IO.FileSystemAclExtensions]::SetAccessControl($directory, $acl)
$lockPath = Join-Path $DataRoot 'owner.lock'
$lock = [IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
try {
    $configPath = Join-Path $DataRoot 'production.json'
    if (!(Test-Path -LiteralPath $configPath)) {
        Copy-Item -LiteralPath (Join-Path $InstallRoot 'config/production.example.json') -Destination $configPath
    }
    if (!(Test-Path -LiteralPath (Join-Path $DataRoot 'apps.json'))) {
        Copy-Item -LiteralPath (Join-Path $InstallRoot 'config/apps.example.json') -Destination (Join-Path $DataRoot 'apps.json')
    }
    $config = Get-ProductionConfig $DataRoot
    $secretPath = Join-Path $DataRoot 'secrets.dpapi.json'
    if (!(Test-Path -LiteralPath $secretPath)) {
        if (Test-Path -LiteralPath (Join-Path $DataRoot 'server.p12')) { throw 'Existing identity has lost its protected secrets. Restore backup; identity reset must be explicit.' }
        $secrets = @{}
        foreach ($name in 'agent','operator','browser','tls') { $secrets[$name] = Protect-LocalSecret (New-RandomSecret) }
        Write-JsonAtomic $secretPath $secrets
    }
    $identityPath = Join-Path $DataRoot 'server-id'
    if (Test-Path -LiteralPath $identityPath) {
        $serverId = [guid]::Parse([IO.File]::ReadAllText($identityPath).Trim()).ToString()
    } else {
        if (Test-Path -LiteralPath (Join-Path $DataRoot 'server.p12')) { throw 'Existing TLS identity has lost its server ID. Restore backup; do not silently reset identity.' }
        $serverId = [guid]::NewGuid().ToString()
        [IO.File]::WriteAllText($identityPath, $serverId)
    }
    $logicalHost = 'devdeck-' + $serverId.Replace('-','') + '.local'
    $certPath = Join-Path $DataRoot 'server.p12'
    if ($RenewCertificate -or !(Test-Path -LiteralPath $certPath)) {
        $secrets = Get-ProductionSecrets $DataRoot
        $previousCertificate = $null
        if (Test-Path -LiteralPath $certPath) {
            $previousCertificate = [Security.Cryptography.X509Certificates.X509Certificate2]::new($certPath, $secrets.tls, ([Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet -bor [Security.Cryptography.X509Certificates.X509KeyStorageFlags]::Exportable))
            $rsa = [Security.Cryptography.X509Certificates.RSACertificateExtensions]::GetRSAPrivateKey($previousCertificate)
            if (!$rsa) { throw 'Existing private key unavailable. Restore identity backup.' }
        } else { $rsa = [Security.Cryptography.RSA]::Create(3072) }
        try {
            $request = [Security.Cryptography.X509Certificates.CertificateRequest]::new('CN=DEVDECK', $rsa,
                [Security.Cryptography.HashAlgorithmName]::SHA256, [Security.Cryptography.RSASignaturePadding]::Pkcs1)
            $san = [Security.Cryptography.X509Certificates.SubjectAlternativeNameBuilder]::new()
            $san.AddIpAddress([Net.IPAddress]::Loopback)
            $san.AddDnsName($logicalHost)
            $request.CertificateExtensions.Add($san.Build())
            $usages = [Security.Cryptography.OidCollection]::new()
            $null = $usages.Add([Security.Cryptography.Oid]::new('1.3.6.1.5.5.7.3.1'))
            $request.CertificateExtensions.Add([Security.Cryptography.X509Certificates.X509EnhancedKeyUsageExtension]::new($usages, $false))
            $cert = $request.CreateSelfSigned([DateTimeOffset]::UtcNow.AddMinutes(-5), [DateTimeOffset]::UtcNow.AddDays(180))
            try {
                $temp = "$certPath.$([guid]::NewGuid().ToString('N')).tmp"
                try {
                    [IO.File]::WriteAllBytes($temp, $cert.Export([Security.Cryptography.X509Certificates.X509ContentType]::Pkcs12, $secrets.tls))
                    [IO.File]::Move($temp, $certPath, $true)
                } finally { if ([IO.File]::Exists($temp)) { [IO.File]::Delete($temp) } }
                [IO.File]::WriteAllText((Join-Path $DataRoot 'server-public.pem'), $cert.ExportCertificatePem())
                Write-JsonAtomic (Join-Path $DataRoot 'certificate.json') @{
                    serverId=$serverId; hostname=$logicalHost
                    publicKeySha256=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($rsa.ExportSubjectPublicKeyInfo()))
                    fingerprint=$cert.GetCertHashString([Security.Cryptography.HashAlgorithmName]::SHA256)
                    expires=$cert.NotAfter.ToUniversalTime().ToString('O')
                    wifiAddress=''
                }
            } finally { $cert.Dispose() }
        } finally { $rsa.Dispose(); if ($previousCertificate) { $previousCertificate.Dispose() } }
    }
    Update-ProductionSchema $DataRoot
    Write-Host "Production configuration ready in $DataRoot."
    if ($RenewCertificate) { Write-Host 'The existing private key was retained. SPKI-paired controllers keep trust; legacy certificate-pinned controllers require secure re-pairing.' }
} finally { $lock.Dispose() }
