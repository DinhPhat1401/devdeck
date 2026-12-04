# DEVDECK 1.10.0-rc.4 — evaluation candidate (unreleased)

**NOT READY. No stable release or publication has occurred.** Application ID remains `com.devdeck.app`; Android versionCode15 follows code14. Assembly identity remains1.10.0.0. Exact artifact hashes, build revision, source digest and signing status belong to the generated manifest. No Git tag is created.

## Changes

The local Windows Host and Android Controller retain their existing architecture: approved QR pairing, trusted devices, USB-first/TLS Wi-Fi transport, shared telemetry, allowlisted applications/macros/workspaces, widgets, adaptive monitoring and native Tray.

This candidate includes Phase11 remediation described in `docs/PHASE11_RESUME_REPORT.md`: display UInt32 connector handling and readback, strict scheduled-task ownership, short-lived benchmark authentication and compatible dependency patches. It also refreshes native Windows setup/management and dashboard presentation. Windows uses shared dark chrome, DPI scaling, readable reports and scrollable actions. The dashboard adds portrait quick navigation, keyboard access and clearer responsive cards while preserving light/OLED preferences. No new hardware control, sampler or authentication bypass is introduced.

## Verification and limitations

Earlier rc.2 checkpoint: frontend lint,37 Vitest and24 Playwright tests PASS; six native form constructor/theme/safety contracts PASS. Current rc.3 includes two additional Settings tests and eight native forms; see WINDOWS_HOST_UX_REPORT.md for its fresh full-build results. Setup was visually inspected in an isolated ordinary-user Windows preview. Viewports include640×360,800×360,360×640, plus320px/1440px overflow checks. Offline readings remain unavailable. These checks do not prove physical Android rendering or every Windows display scale.

Exact candidate build/package results are recorded in `docs/UI_REFRESH_REPORT.md` and generated `build-results.json`. A compiler success does not mean installer installation. Prior isolated brightness readback/restoration and security tests are historical scoped evidence; no disruptive hardware test is repeated for this UI update.

Remaining gates: RA-101-003 independent Spring advisory/maintenance review; physical LAN/failover/DHCP; clean Windows install/upgrade/uninstall/logon; exact Android installation/update and hardware UI; authorized signing; project license; Mono/native/MPL/LGPL redistribution obligations; longer stability/performance validation. Patched dependency evidence reduces21 prior matches to two conditional Spring advisories; this is not independent security sign-off.

## Installation and compatibility

Evaluation target: Windows11 x64 interactive user, Java21 x64, ASP.NET Core Runtime10, .NET Desktop Runtime10 and PowerShell7.4+. Optional USB needs official ADB Platform Tools/vendor drivers and explicit physical-device selection. G-Helper is optional. Runtimes are not bundled or silently downloaded. Development tools are not required for installed operation.

Android declares minAPI24/targetAPI36, requires WebView111+. Scoped physical evidence is limited to Android14; older devices/tablets and this exact APK are not verified. Assets are bundled. See `docs/INSTALLATION.md`, `docs/PAIRING.md` and `docs/COMPATIBILITY.md`.

## Security, signing and upgrades

Local owner approval, short-lived credentials, Android Keystore, TLS hostname/SPKI checks, loopback Agent authentication, explicit private-adapter approval and revocation remain mandatory. ADB reverse mapping cannot cryptographically attribute an HTTP client to a specific phone. Never disable TLS verification, Firewall, SmartScreen or Android protections.

Windows installer is unsigned. Debug APK uses a test signer and is for testing only. Unsigned release APK is **not directly installable**. No production signing key is generated or replaced. Preserve Host identity/private data and Android signing identity during upgrades; do not uninstall to hide a signing mismatch. Checksums verify bytes, not publisher identity. Project license is owner-pending; redistribution review is not legal advice.

## Performance

No new benchmark is claimed. Prior Phase10.1 observations were short Windows-loopback/three-process samples, not physical USB/Wi-Fi RTT or long-term guarantees. See `docs/BENCHMARK.md`. Shared telemetry is unchanged; pure resource tiles are memoized without increasing hardware sampling.

## GitHub description draft

DEVDECK1.10.0-rc.4 is an unpublished evaluation candidate with refreshed native Windows management and responsive Android dashboard. Signing, legal clearance, independent security review and physical installation/transport gates remain open. Do not label stable or publish automatically.

## Tóm tắt tiếng Việt

Bản thử nghiệm làm gọn giao diện Windows và mobile, giữ nguyên pairing và điều khiển hiện có. Chỉ dùng APK debug để thử; APK release chưa ký không cài trực tiếp được. Chưa đủ điều kiện phát hành công khai. Xem `docs/INSTALLATION.md` và `docs/PAIRING.md`.


## Native Windows Host UX continuation

This candidate additionally includes native Host Overview, grouped Tray navigation, explicit local browser session UI, library/editor application management, clearer USB/LAN/trusted-device flows, pinned pairing decisions and original Windows branding. See docs/WINDOWS_HOST_UX_REPORT.md for actual verification and remaining limits. This presents existing capabilities; no hardware feature or backend architecture is added.


## English / Vietnamese UI

This candidate adds local English/Vietnamese selection in Windows Host/Setup/Tray and dashboard/Android Settings/Connection. The bundled shared catalog preserves technical terms, user names, paths, IDs, API payloads and credentials. Live changes retain inputs and command state; native UI preferences use atomic writes. OS dialogs and raw technical diagnostics retain their platform/provider language. No cloud translation service or new dependency. Actual build/verification and physical limitations: docs/LOCALIZATION_REPORT.md; usage: docs/LOCALIZATION.md.
