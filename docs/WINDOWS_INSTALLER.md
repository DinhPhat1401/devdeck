# Windows installer release candidate

Build the full Windows ZIP, verify its SHA256SUMS manifest, extract it to a clean staging directory, then run scripts/build-installer.ps1 -ReleaseDirectory with your Inno Setup ISCC.exe on PATH or -IsccPath. The installer is per-user and requires PowerShell 7.4+, Java 21 x64, ASP.NET Core 10 and .NET Desktop Runtime 10. Obtain ADB Platform Tools from Android when USB is required. No shared runtimes or ADB package are redistributed.

The installer includes a Start Menu tray shortcut, optional desktop shortcut and an unchecked optional at-logon task. It provisions the usual production data root and can open the native tray. Use the tray Pair Android Device item and the [production guide](PRODUCTION.md). The USB selection step remains explicit.

Before upgrading, choose Exit from the tray so the supervisor can stop its backend and Agent. Installer setup checks the previous install's stop script before replacement and refuses to proceed when it cannot stop the host. Pairing, preferences, certificates, layouts, macros and workspace profiles are stored outside the install directory. Preserve that data root when upgrading or rolling back. The older host may continue to read the previous plain configuration; new monitoring preference storage is a separate file.

The uninstaller stops DEVDECK and removes installer-owned shortcuts and the optional scheduled task. It preserves the configuration directory by default. If you intend to erase credentials and application data, remove the explicitly named %LOCALAPPDATA%/DEVDECK/production directory after uninstalling. Remove any firewall rule you manually created. Shared runtimes and shared ADB server are preserved. Verify actual installer build and lifecycle outcomes in [PROGRESS.md](PROGRESS.md).

The locally built RC uses Inno Setup 7.1.1 with its non-commercial compiler license and is unsigned. Distribution remains subject to the applicable compiler license and the Phase 9 release process.
