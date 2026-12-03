# Troubleshooting

- **Setup cannot start:** Tray → Setup / Compatibility → Check dependencies. Java21, ASP.NET Core10, Desktop10, PowerShell7.4+ must be available to the current user. Use official links and restart the tray after runtime installation.
- **Occupied port:** Do not terminate unrelated processes. Use a deliberate separate development profile/ports. Supervisor ownership matches PID/session/start time/path; it refuses unintended duplicate instances.
- **Missing sensors/battery/GPU/fans:** Unsupported/unknown is normal, not measured zero. GPU polling defaults avoid unnecessary wakeups. Do not elevate the Host or change power plans to make a card appear.
- **G-Helper absent:** General startup works. ASUS commands require relevant manufacturer, explicitly verified version and compatible interactive hotkeys. No utility/driver is auto-installed.
- **USB unavailable:** Use a data cable, unlock and authorize only your own computer. Install official Platform Tools/vendor driver when required, choose adb.exe and register the exact physical phone. Agent alone mutates mappings. Never use public ADB, wireless debugging or remove another application's mapping.
- **Pairing rejected:** Obtain a fresh Windows invite, scan through a trusted local channel, compare values and approve. Used/expired QR, mismatched hostname/key, unapproved adapter or rejected approval must fail. Do not disable TLS verification. Check clocks and route.
- **Disconnected on reopen:** Explicit Disconnect persists. Press Reconnect. Background suspension stops old streams and releases display overrides. Ambiguous refresh needs secure re-pairing, not automatic retry.
- **Wi-Fi unavailable:** Approve the actual private adapter on Windows and enable LAN deliberately. Public/unknown classification disables it. Any owner-created Firewall rule must restrict the private profile, assigned address, TCP8443 and intended local subnet. Never allow Agent8765/ADB5037 from LAN, forward router ports or disable Firewall. USB-only needs no LAN rule.
- **Certificate renewal:** Supported same-key renewal preserves SPKI/hostname trust. Lost identity/key requires explicit recovery/re-pairing. Never copy credentials from another Host.
- **APK update rejected:** Check applicationId, versionCode and signing certificate. Unsigned release is not installable. Do not uninstall to mask mismatch; obtain a correctly signed update. Follow official developer-verification/USB approval steps.
- **Old phone guidance:** Update WebView/Chrome through a trusted store. A device without compatible WebView is unsupported even if minSdk accepts installation.
- **Application missing:** Discovery is narrow, not a disk scan. Browse/approve locally; remote clients cannot provide paths. Reload stale revisions. Missing/disabled apps never produce fabricated launch success.
- **Migration failed:** Stop Host, preserve private backups/logs, restore a consistent profile and matching application version. Never regenerate identity over existing trust or publish private backups.

Diagnostics export is bounded/allowlisted. Review before sharing; never attach production.json, DPAPI secrets, server.p12, raw ADB output, QR payloads or personal application definitions. See SECURITY.md for private reporting. No benchmark results are invented.
