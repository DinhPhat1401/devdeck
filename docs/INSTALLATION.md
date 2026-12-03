# Installation — 1.10.0-rc evaluation candidate

Public distribution remains blocked by RELEASE_READINESS.md. Verify provenance, SHA-256 and signing status before executing any candidate.

## Windows Host

Candidate target: Windows11 x64, signed-in interactive user. ARM64/x86, older Windows and other operating systems are outside this installer target. Install Java21 x64, ASP.NET Core Runtime10, .NET Desktop Runtime10 and PowerShell7.4+ deliberately from official providers listed in config/runtime-dependencies.json. No Node, Maven, .NET SDK, Gradle or Android Studio is needed for ordinary Host use. The installer checks dependencies; it does not silently download or execute their installers.

The evaluation Inno installer is unsigned, not a signed public release. Application files default to `%LOCALAPPDATA%/Programs/DEVDECK Host`; Start Menu shortcut is provided, desktop shortcut/logon startup are opt-in. Mutable data is separate at `%LOCALAPPDATA%/DEVDECK/production`, restricted to the user and SYSTEM. Never install somebody else's private runtime profile.

Open notification-area Tray → Setup / Compatibility. Check dependencies, initialize the Host, start it and request read-only capability detection. Initialization creates an independent UUID/key and random DPAPI-protected secrets. Choose official adb.exe and explicitly register a physical phone for USB, or configure private LAN for Wi-Fi. Open Pair Controller, compare the matching values and approve on Windows. Finish setup after Host readiness. Dashboard customization occurs on the paired Controller.

G-Helper/drivers are not installed or required. Optional ASUS integration needs detected ASUS hardware and an owner-verified compatible interactive G-Helper process. General controls stay independent. Ordinary DEVDECK never runs as SYSTEM/admin.

## Android Controller

Install a legitimately signed APK from a trusted source. The RC supplies a debug APK for authorized testing and an unsigned release artifact; unsigned release is not directly installable. Package `com.devdeck.app`, versionName `1.10.0-rc`, versionCode `11` remain stable. Compatible updates require the same signing identity and appropriate version code. Do not uninstall merely to hide a signature mismatch.

Follow normal Android sideload prompts; enable installation only from the intended trusted source when needed. No root is required. USB debugging is for ADB reverse, not Wi-Fi-only operation. See PAIRING.md and RELEASE_GUIDE.md for current developer-verification requirements; do not bypass protections.

The APK declares API24 and targets API36. Its Tailwind4 dashboard needs WebView111+; outdated/unknown versions get local update guidance. Android14/API34 is the physical test target. Older versions/tablets remain unverified even if installation succeeds. Assets are bundled and available without Internet; actual telemetry/controls still need a trusted Host.

## Upgrade and recovery

Exit the tray before upgrading. Keep the same private data directory and Android signing identity. UUID/key, trusted devices, secrets, macros, workspaces and layouts are retained. Schema1 configuration is validated, backed up in private `backups/`, then atomically migrated to schema2 while preserving unknown fields. Unsupported/invalid schema is not replaced.

Back up a consistent complete profile with appropriate access control. DPAPI files belong to the Windows user/machine and are not portable credentials. On failed upgrade, stop Host and restore matching application/configuration backups; never combine unrelated identities or silently generate replacement keys.

## Uninstall

Exit DEVDECK. Uninstall removes application files, owned shortcuts and user startup task. Controlled stop handles only verified owned processes/mappings; uncertain USB ownership is left for review. No automatic firewall rule is created; manually added rules require explicit owner cleanup.

Default is to retain user data. Explicit deletion confirmation invokes constrained default-current-user-profile cleanup; invalid identity/configuration, reparse points and active owned processes are rejected. Custom profiles require manual review. Shared Java/.NET/PowerShell/ADB/drivers are never removed. Revoke Controllers through Trusted Devices as appropriate.

Clean-VM installer GUI, upgrade and destructive uninstall are NOT TESTED here. Compilation/script tests do not certify those workflows.

The guarded data-removal script passed isolated workspace tests for explicit confirmation, active-lease rejection, reparse-point rejection before deletion and preservation of unrelated sibling data. This does not verify the real installer GUI or deletion of a real user profile.
