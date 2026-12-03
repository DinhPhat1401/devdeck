# Current production candidate — Phase 10

Use INSTALLATION.md and RELEASE_GUIDE.md for 1.10.0-rc. This is an unsigned internal candidate, NOT READY for public distribution. Ordinary setup is through native Tray → Setup / Compatibility. Target Windows11x64; Java21, ASP.NET Core10, Desktop10 and PowerShell7.4+ are external prerequisites. No Node/development server is needed. Private state is per-user, separate from installed files; schema2 migrations preserve identity and backups. Android needs WebView111+ in addition to declared API24. Historical commands/versions below are not current release approval.

---

# DEVDECK 1.9.2 production preparation on Windows

Phase 9.2 requires independent re-audit before production release. See [PAIRING.md](PAIRING.md) and [PHASE92_REPORT.md](PHASE92_REPORT.md) for the current protocol and verified limits.

## Install and start

Install Java 21 x64, ASP.NET Core Runtime 10 x64, .NET Desktop Runtime 10 x64 for the tray, PowerShell 7.4 or newer, and Android SDK Platform Tools if using USB. Build hosts also need Maven 3.9, Node.js/npm, .NET SDK 10, JDK 21 and Android platform 36 with the Gradle wrapper. Runtime installs do not require Node.js, Maven, a development server or the Android build toolchain. Extract the Windows ZIP to a permanent directory writable by the interactive user. Verify the per-file SHA256SUMS manifest.

From the extracted directory, run:

```powershell
.\scripts\setup.ps1 -Production
.\scripts\start.ps1
.\scripts\status.ps1
```

The Windows release includes the backend JAR, built static assets, portable .NET binaries, configuration templates, lifecycle/USB scripts and documentation. The optional browser dashboard is served by Spring from http://127.0.0.1:10000. Run status.ps1 -ShowBrowserToken to issue a five-minute local-only access token and paste the value into the local dashboard Settings. The browser only keeps its bearer in memory. Restart and stop use restart.ps1 and stop.ps1. The supervisor verifies owned process PID, process start time, image and Windows session. Stop requests graceful shutdown first, then only the supervisor can terminate a verified child that fails to exit.

The default data root is %LOCALAPPDATA%/DEVDECK/production. It contains configuration, private keystore, DPAPI files, device registry, USB selection and logs. Keep it inside the operator's Windows profile. Do not sync or share that folder. The public-key fingerprint is public, but it must be transferred through an independently trusted local channel. The certificate and encrypted secrets are generated on the Windows host, outside the ZIP. For a separate installation or smoke run, use -DataRoot with a different directory and non-conflicting ports.

## Android USB registration and pairing

1. Install the debug APK for testing, or sign the unsigned release APK with your own protected release identity. Existing debug installations must keep the same signing identity to retain data.
2. Enable USB debugging, connect a data cable, unlock the phone and explicitly authorize the trusted Windows computer.
3. Start the Host. Open its native tray → **Register USB Phone**, explicitly select the phone and approve registration. If connected phones have indistinguishable model names, disconnect the others before selecting. Scripts/connect-usb.ps1 remains an explicit registration alternative and delegates mutations to the Agent.
4. Open tray → **Pair Android Device**. On Android open Connection → **Scan Windows QR**, select USB and request a permission profile. Compare the verification values; explicitly approve and assign permissions on Windows.
5. Choose USB_ONLY if desired. A stored reverse mapping alone does not authenticate a controller or prove exact physical-client attribution. See [PAIRING.md](PAIRING.md) for the protocol and residual limitation.

Pairing expires after 120 seconds and is closed by default. Old permanent tokens require secure re-pairing. The old status.ps1 -PairDevice workflow is retired. Unpair on Android revokes only itself where confirmed; the Windows Trusted Devices window handles owner revocation and permission management.

## Optional private Wi-Fi and identity renewal

Use tray → **Private LAN / USB Only** and explicitly select a Windows PRIVATE adapter. The listener follows the approved adapter's private address, so DHCP changes do not require source, properties or hardcoded IP edits. Both transport modes retain the same Host key and device identity. DNS-SD is an untrusted address hint; manual private address/hostname entry is available when multicast is blocked. Native TLS keeps the stable logical hostname and provisioned key pin while routing directly through the Android Wi-Fi Network. Public/unknown adapters disable LAN. No Internet validation or cellular fallback is required.

Keep Windows Firewall enabled. A Windows administrator may explicitly create narrowly scoped rules for the selected interface, actual Java executable, private profile, required port and local subnet. For example, substitute the actual executable and selected interface alias:

```powershell
$javaExe = (Get-Command java.exe).Source
New-NetFirewallRule -DisplayName 'DEVDECK private HTTPS' -Direction Inbound -Action Allow -Profile Private -Program $javaExe -Protocol TCP -LocalPort 8443 -InterfaceAlias 'Wi-Fi' -RemoteAddress LocalSubnet
# Optional DNS-SD discovery, if the existing private-network policy blocks it:
New-NetFirewallRule -DisplayName 'DEVDECK private discovery' -Direction Inbound -Action Allow -Profile Private -Program $javaExe -Protocol UDP -LocalPort 5353 -InterfaceAlias 'Wi-Fi' -RemoteAddress LocalSubnet
```

Do not open 5037, 10000, 8444 or 8765 to the LAN or Internet, disable the firewall, enable wireless ADB or configure router forwarding. These commands are documentation only; setup never executes them. Run the Host as the ordinary interactive user, not administrator or SYSTEM. Re-check an explicitly installed firewall rule after a Java path/interface-name change.

Use setup.ps1 -Production -RenewCertificate before certificate expiry. It preserves the private key and stable hostname SAN, so SPKI-paired clients retain trust. Legacy leaf-pinned clients need secure re-pairing. Restore a complete consistent identity backup if UUID, protected secrets or private key are lost. Never silently replace the Host identity. [Microsoft firewall command reference](https://learn.microsoft.com/powershell/module/netsecurity/new-netfirewallrule)

## Sign the APK

On a build host run scripts/build-android.ps1 -SigningKeystore with your protected keystore and optional -KeyAlias. apksigner prompts for credentials. Preserve the same release key for upgrades, and store it separately from the project. A debug-signed app cannot be upgraded in place with a different release key. Back up application settings as appropriate before making any signature-changing install. Android API 24 (Android 7.0) is the minimum. [Android apksigner reference](https://developer.android.com/tools/apksigner)

## Optional automatic startup

Explicitly run scripts/autostart.ps1 -Action Install from the permanent extracted path to register the current user's interactive, non-elevated Task Scheduler entry. Enable, Disable, Status and Remove are separate actions. It stays active to supervise processes and Task Scheduler retries a failed supervisor up to three times. A clean stop does not trigger a restart. Logs are under the production data root. Installing the release does not alter Windows startup settings. The scheduled task starts the existing lightweight native tray in the logged-in user session; that tray delegates lifecycle work to the single supervisor. Use its pairing/devices/USB/LAN windows or the status and lifecycle scripts for daily management.

## Diagnostics and performance

Use scripts/diagnostics.ps1 -OutputPath diagnostics.json for allowlisted startup/USB events and measured process working set, private bytes and CPU share over a short sample. Spring logs structured JSON with size and age rotation. The supervisor limits redirected component logs and retains the previous run. On Android or browser, open **Connection → Connection benchmark** for p50/p95/p99 of observed RTT, harmless command acknowledgement, telemetry sample intervals and foreground WebView frame spacing. Use the operator marker immediately before unplug/replug to measure marker-to-connected duration. Exported benchmark JSON omits secrets and device identifiers. Frame intervals are an indicator of WebView responsiveness, not hardware-renderer profiling. A route without observations reports unavailable.

Diagnostics never need a real macro, app launch or hardware write. To troubleshoot a missing USB connection, check the authorized device list and dedicated reverse port. For Wi-Fi check the assigned interface, address, TLS fingerprint, private firewall rule and device network. For Agent startup check the ASP.NET Core Runtime 10 and interactive session. Hardware functionality still depends on Windows hardware/driver support. See [HARDWARE.md](HARDWARE.md).

## Build and uninstall

Use a clean checkout or build copy. Run scripts/build.ps1 to run the suites and produce Windows ZIP and separate APKs. Use scripts/build-android.ps1 for Android alone. The locked frontend manifest, explicit package versions, Gradle wrapper, fixed Maven archive timestamps and sorted fixed-time ZIP entries keep the build inputs and archive packaging repeatable.

To uninstall, disable USB restoration using the tray or disconnect-usb.ps1 -DataRoot while the authenticated Agent is still running; it removes only verified owned mappings. Then stop the stack and explicitly remove the optional scheduled task. Remove any firewall rule you explicitly created. Uninstall the Android package from Android Settings. Delete the extracted Windows release and, only if you also want to erase configuration, credentials and dashboard state, the production data folder. Normal shutdown removes verified owned reverse mappings while preserving approval for automatic restoration and preserving paired credentials. Unreachable or uncertain mappings are left untouched.
