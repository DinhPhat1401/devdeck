#Requires -Version 7.4
param([Parameter(Mandatory)][string]$Keystore)
$ErrorActionPreference = 'Stop'
$resolved = (Resolve-Path -LiteralPath $Keystore -ErrorAction Stop).Path
$securePassword = Read-Host 'PKCS#12 keystore password' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    $certificate = [Security.Cryptography.X509Certificates.X509Certificate2]::new(
        $resolved, $password, [Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet)
    try { [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($certificate.RawData)) }
    finally { $certificate.Dispose() }
} finally {
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    $password = $null
    $securePassword.Dispose()
}
