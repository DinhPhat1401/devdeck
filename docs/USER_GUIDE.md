# Installed Windows Host management

Open DEVDECK Host from Start Menu or double-click its Tray icon. The native overview separates process state, authenticated API reachability, USB tunnel status and private LAN status; registered client count does not mean connected phones. Navigation opens Setup, Pair Android, Trusted Devices, USB, Private Wi-Fi, approved apps and logs. Closing the window retains the Tray; Stop/Exit use the existing owned supervisor.

Open dashboard presents Local Browser Access: explicitly create a short-lived session, open the loopback dashboard, copy the temporary token and paste into Settings / Device access. Clipboard is shared with local apps/history; never share or paste into another site. No token enters a URL/file/log or renews automatically. Android Settings uses its existing paired Host instead.

The original Windows icon is shared by installer, EXE, Tray and management windows. Source/visual/build limits: WINDOWS_HOST_UX_REPORT.md. UI changes do not verify actual installation or hardware behavior.

# Windows and mobile presentation update

The setup and management windows use shared native dark chrome, DPI sizing and scrollable content. The dashboard preserves appearance preferences and adds portrait Home/Deck/Apps/Connect shortcuts, keyboard Skip to content and safe-area spacing. Connection/permission states and unavailable sensors remain authoritative; the appearance update does not enable unavailable controls. See UI_REFRESH_REPORT.md for verification limits.

# User guide

Phase11 candidate1.10.0-rc.1 is NOT READY. Features below describe implemented behavior, not universal physical acceptance. Actual display discovery fails on the validation laptop (RA-101-004); brightness must not be presented as working there. Real master volume/mute/readback/restore was verified in Phase10.1. Other controls, Wi-Fi failover, Tray GUI/logon and fresh APK lifecycle remain to validate. See COMPATIBILITY.md, TEST_MATRIX.md and RELEASE_BUILD_REPORT.md before evaluation; do not install unsigned APK or bypass security protections.

Use Windows Tray to Start/Stop/Restart, open the optional loopback dashboard, inspect status/logs, pair Controllers, manage Trusted Devices, register USB, configure private LAN and approve applications. Setup / Compatibility guides first run without terminal commands. Optional logon startup is a deliberate user-scoped interactive task, never SYSTEM.

An unpaired Android Controller opens setup with QR scanning, nearby untrusted Host hints and manual private endpoint hints. Trust comes from the Windows pairing window. Compare verification values and explicitly approve the least required permissions there. MONITOR_ONLY reads telemetry, BASIC_CONTROL adds ordinary controls, FULL_CONTROL adds approved apps/macros/performance but never owner administration.

Connection → Auto (USB first) prefers an authenticated approved reverse route, falls back only to the paired Host on Wi-Fi and waits for stable USB before restoration. USB-only excludes Wi-Fi route selection. Wi-Fi-only needs no ADB. Charging/Wi-Fi association is not connectivity. Switching/disconnected transport suspends commands; ambiguous effects use operation-status checks, not automatic replay.

Disconnect preserves pairing and pauses automatic reconnection across app restarts. Reconnect explicitly resumes it. Change computer pauses the old Host and opens replacement pairing. New credentials replace the active encrypted profile without merging old credentials. Only one Host is active; no multi-computer selector is advertised. Old layout caches remain scoped by Host identity. Returning to a replaced/forgotten Host requires re-pairing. Forget/Unpair deletes local credentials; if revocation cannot be confirmed, revoke from the old Windows Host's Trusted Devices.

Home/Monitor display real readings or unavailable states. Zero is valid. Hardware compatibility details distinguish unsupported, temporarily unavailable, permission required, disabled and unknown. Refresh reads cached observations; Windows setup requests bounded read-only detection. No battery on desktops is normal. ASUS profiles are hidden on other manufacturers. Device/driver support determines audio, display and media controls.

Dashboard editing supports widgets, pages/workspaces, bounded import/export and local display preferences. New layouts include generic Coding, Meeting, Entertainment and System Monitoring templates; their application IDs need local approval. Existing layouts are preserved. Fullscreen, haptics, keep-awake and dimming remain foreground-scoped; Android screen pinning is user-managed.

Tray → Approved Applications discovers a narrow known catalog using App Paths and known per-user installation locations. Missing means not detected there, not absent everywhere. Review/browse an executable, fixed JSON-array arguments, enable and explicitly approve locally. Discovery never installs, launches or approves. Controllers cannot register paths/arguments. Revision conflicts require reload. Existing HTTPS entries are preserved; this first native editor focuses on executables.

Macros use existing bounded action types and approved identifiers. Imports cannot add arbitrary code/shell commands. Check applications/device IDs/capabilities before execution; disruptive operations need confirmation. Never benchmark with real macros or launches. See TROUBLESHOOTING.md and HARDWARE.md for limits.
