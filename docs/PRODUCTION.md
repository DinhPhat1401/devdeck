# DEVDECK 1.8 production on Windows

## Install and start

Install Java 21 x64, ASP.NET Core Runtime 10 x64 (which includes the required .NET runtime), PowerShell 7.4 or newer, and Android SDK Platform Tools if using USB. Build hosts also need Maven 3.9, Node.js/npm, .NET SDK 10, JDK 21 and Android platform 36 with the Gradle wrapper. Runtime installs do not require Node.js, Maven, a development server or the Android build toolchain. Extract the Windows ZIP to a permanent directory writable by the interactive user. Verify the per-file SHA256SUMS manifest.

From the extracted directory, run:

```powershell
.\scripts\setup.ps1 -Production
.\scripts\start.ps1
.\scripts\status.ps1
```

The Windows release includes the backend JAR, built static assets, portable .NET binaries, configuration templates, lifecycle/USB scripts and documentation. The optional browser dashboard is served by Spring from http://127.0.0.1:10000. Run status.ps1 -ShowBrowserToken and paste the value into the local dashboard Settings. The browser only keeps its bearer in memory. Restart and stop use restart.ps1 and stop.ps1. The supervisor verifies owned process PID, process start time, image and Windows session. Stop requests graceful shutdown first, then only the supervisor can terminate a verified child that fails to exit.

The default data root is %LOCALAPPDATA%/DEVDECK/production. It contains configuration, private keystore, DPAPI files, device registry, USB selection and logs. Keep it inside the operator's Windows profile. Do not sync or share that folder. The PIN fingerprint is public, but it must be transferred through an independently trusted local channel. The certificate and encrypted secrets are generated on the Windows host, outside the ZIP. For a separate installation or smoke run, use -DataRoot with a different directory and non-conflicting ports.

## Android USB-only setup and pairing

1. Install the signed release APK using Android's package installer or ADB. The published local artifacts are a debug APK and an unsigned release APK. Only the debug APK is directly installable without your release key.
2. On your phone, enable developer options and USB debugging. Use a USB data cable, unlock it, and accept the computer's debugging fingerprint only if the computer is trusted.
3. On Windows run .\scripts\connect-usb.ps1 and explicitly select the authorized phone. This creates a dedicated ADB reverse mapping from the phone's port 8444 to Windows loopback 8444. The Agent restores only that mapping for the selected device.
4. Run .\scripts\status.ps1 -PairDevice. It shows a single-use code valid for five minutes, the endpoint, and the local SHA-256 fingerprint.
5. On Android open **Connection**. Enter https://127.0.0.1:8444 for pairing and USB, leave Wi-Fi blank, enter the fingerprint and code, and tap **Verify and pair**. Choose **USB only** to restrict the client. The server defaults to Wi-Fi disabled. Both the release and debug APK work with production USB HTTPS.

An expired or consumed code cannot be reused. A new invitation replaces the current invitation. Restart invalidates operator-generated outstanding invitations. Do not send codes or browser tokens in chat. Unpair/revoke from the existing authenticated device endpoints. The selected fingerprint anchors certificate trust and Android still checks the URL hostname and certificate validity. The agent and local operator endpoint remain loopback-only.

## Optional Wi-Fi and certificate renewal

Stop DEVDECK, edit production.json and set wifiEnabled to true and wifiAddress to a static private IP assigned to the intended Windows interface. Regenerate the local certificate with setup.ps1 -Production -RenewCertificate and start again. Enter https://PRIVATE_IP:8443 as the Wi-Fi URL during pairing. Bracket IPv6 literal addresses when entering URLs. Use **Auto (USB first)** to allow fallback. The certificate covers both that Wi-Fi IP and 127.0.0.1.

Keep the firewall enabled. For a trusted Private profile, an administrator may explicitly allow only the selected LAN IP, interface and HTTPS port from the local subnet. For example, replace the IP and interface alias with the actual values:

```powershell
New-NetFirewallRule -DisplayName 'DEVDECK private Wi-Fi HTTPS' -Direction Inbound -Action Allow -Profile Private -Protocol TCP -LocalPort 8443 -LocalAddress 192.168.1.20 -InterfaceAlias 'Wi-Fi' -RemoteAddress LocalSubnet
```

Do not create inbound rules for 5037, 10000, 8444 or 8765 or configure router port forwarding. Renew a certificate before it expires. Confirm the new fingerprint on Windows, revoke obsolete device credentials if necessary, then pair phones using the new trusted fingerprint. An unexpected certificate change fails closed. [Microsoft firewall command reference](https://learn.microsoft.com/powershell/module/netsecurity/new-netfirewallrule)

## Sign the APK

On a build host run scripts/build-android.ps1 -SigningKeystore with your protected keystore and optional -KeyAlias. apksigner prompts for credentials. Preserve the same release key for upgrades, and store it separately from the project. A debug-signed app cannot be upgraded in place with a different release key. Back up application settings as appropriate before making any signature-changing install. Android API 24 (Android 7.0) is the minimum. [Android apksigner reference](https://developer.android.com/tools/apksigner)

## Optional automatic startup

Explicitly run scripts/autostart.ps1 -Action Install from the permanent extracted path to register the current user's interactive, non-elevated Task Scheduler entry. Enable, Disable, Status and Remove are separate actions. It stays active to supervise processes and Task Scheduler retries a failed supervisor up to three times. A clean stop does not trigger a restart. Logs are under the production data root. Installing the release does not alter Windows startup settings. There is no separate tray process. Use status and lifecycle scripts for daily management.

## Diagnostics and performance

Use scripts/diagnostics.ps1 -OutputPath diagnostics.json for allowlisted startup/USB events and measured process working set, private bytes and CPU share over a short sample. Spring logs structured JSON with size and age rotation. The supervisor limits redirected component logs and retains the previous run. On Android or browser, open **Connection → Connection benchmark** for p50/p95/p99 of observed RTT, harmless command acknowledgement, telemetry sample intervals and foreground WebView frame spacing. Use the operator marker immediately before unplug/replug to measure marker-to-connected duration. Exported benchmark JSON omits secrets and device identifiers. Frame intervals are an indicator of WebView responsiveness, not hardware-renderer profiling. A route without observations reports unavailable.

Diagnostics never need a real macro, app launch or hardware write. To troubleshoot a missing USB connection, check the authorized device list and dedicated reverse port. For Wi-Fi check the assigned interface, address, TLS fingerprint, private firewall rule and device network. For Agent startup check the ASP.NET Core Runtime 10 and interactive session. Hardware functionality still depends on Windows hardware/driver support. See [HARDWARE.md](HARDWARE.md).

## Build and uninstall

Use a clean checkout or build copy. Run scripts/build.ps1 to run the suites and produce Windows ZIP and separate APKs. Use scripts/build-android.ps1 for Android alone. The locked frontend manifest, explicit package versions, Gradle wrapper, fixed Maven archive timestamps and sorted fixed-time ZIP entries keep the build inputs and archive packaging repeatable.

To uninstall, stop the stack and remove the optional scheduled task. Remove the owned USB mapping first using disconnect-usb.ps1 -DataRoot with the production directory. Remove any firewall rule you explicitly created. Uninstall the Android package from Android Settings. Delete the extracted Windows release and, only if you also want to erase configuration, credentials and dashboard state, the production data folder. Normal shutdown preserves approved mappings and credentials.
