# Windows installer release candidate

## Phase 9.2 installation and upgrade

Install binaries separately from private per-user data. Run setup.ps1 -Production once as the logged-in user; use the existing supervisor and lightweight native tray. PowerShell 7.4+ (pwsh.exe), Java 21, ASP.NET Core Runtime 10 and .NET Desktop Runtime 10 for the tray remain required. Retaining the tested supervisor avoids introducing a second lifecycle manager; ADB runtime restoration itself is in C#, never a PowerShell polling process. Missing PowerShell produces an actionable tray error. Windows PowerShell 5.1 is unsupported.

Upgrade existing production data with setup.ps1 -Production -RenewCertificate to add the stable logical SAN while retaining the RSA key. Preserve the complete protected identity/registry directory; do not copy a developer runtime directory into another installation. Legacy permanent device tokens require owner-approved re-pairing. Pairing, Trusted Devices, USB registration and private LAN selection now live in the tray. No fixed LAN IP editing is needed. Autostart still changes only through the explicit existing Task Scheduler actions, runs Interactive/Limited and uses bounded failure retries. See [PAIRING.md](PAIRING.md).


Phase 9.1 corrects the optional logon task to launch `DevDeck.Tray.exe --autostart --data-root ...` as the logged-in limited user. The tray delegates startup to the existing hidden supervisor; it does not implement a second process manager. Runtime status requires a recent heartbeat plus matching manager/backend/Agent PID, session, start time and executable path. Existing configured logon tasks must be explicitly reinstalled using `scripts/autostart.ps1 -Action Install` from the updated package; builds do not change Windows startup configuration. Validate real logon/crash/upgrade behavior in an isolated account before release.

Build the full Windows ZIP, verify its SHA256SUMS manifest, extract it to a clean staging directory, then run scripts/build-installer.ps1 -ReleaseDirectory with your Inno Setup ISCC.exe on PATH or -IsccPath. The installer is per-user and requires PowerShell 7.4+, Java 21 x64, ASP.NET Core 10 and .NET Desktop Runtime 10. Obtain ADB Platform Tools from Android when USB is required. No shared runtimes or ADB package are redistributed.

The installer includes a Start Menu tray shortcut, optional desktop shortcut and an unchecked optional at-logon task. It provisions the usual production data root and can open the native tray. Use the tray Pair Android Device item and the [production guide](PRODUCTION.md). The USB selection step remains explicit.

Before upgrading, choose Exit from the tray so the supervisor can stop its backend and Agent. Installer setup checks the previous install's stop script before replacement and refuses to proceed when it cannot stop the host. Pairing, preferences, certificates, layouts, macros and workspace profiles are stored outside the install directory. Preserve that data root when upgrading or rolling back. The older host may continue to read the previous plain configuration; new monitoring preference storage is a separate file.

The uninstaller stops DEVDECK and removes installer-owned shortcuts and the optional scheduled task. It preserves the configuration directory by default. If you intend to erase credentials and application data, remove the explicitly named %LOCALAPPDATA%/DEVDECK/production directory after uninstalling. Remove any firewall rule you manually created. Shared runtimes and shared ADB server are preserved. Verify actual installer build and lifecycle outcomes in [PROGRESS.md](PROGRESS.md).

The locally built RC uses Inno Setup 7.1.1 with its non-commercial compiler license and is unsigned. Distribution remains subject to the applicable compiler license and the Phase 9 release process.
