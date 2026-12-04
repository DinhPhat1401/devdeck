# 1.10.0-rc.4 — English / Vietnamese UI (unreleased)

- Shared bundled catalog and persisted live language selectors for Windows Host/Tray/Setup and dashboard/Android.
- Localized navigation, instructions, controls, statuses and accessible metadata while preserving technical terms, identifiers, user values and credentials.
- Regression coverage for placeholder integrity, reload, drafts/custom labels, unchanged pending commands and Windows preference failure recovery.
- Usage/verification: docs/LOCALIZATION.md and docs/LOCALIZATION_REPORT.md. NOT READY; no installation or publication.

# 1.10.0-rc.3 — Native Windows Host UX (unreleased)

- Native Host Overview, single-window activation, grouped Tray and original Windows branding.
- Improved setup, secure pairing, trusted clients, USB/private LAN and approved-application workflows, with clear empty/error/busy states and safe defaults.
- Explicit existing owner-issued temporary browser access UI; Android Settings retains native pairing/Keystore separation.
- Fresh production builds and relevant regression tests pass; exact artifacts/signing/limitations: docs/WINDOWS_HOST_UX_REPORT.md. NOT READY; no hardware feature or publication.

# 1.10.0-rc.2 — Windows and mobile presentation refresh (unreleased)

- Shared accessible native Windows chrome, DPI-aware sizing and independently scrolling setup content.
- Responsive dark dashboard, portrait quick navigation, keyboard skip link, theme preservation and memoized resource tiles.
- No new hardware controls, authentication changes or release-gate waiver. Android versionCode 13; production signing remains unavailable.
- Exact candidate verification is recorded separately in docs/UI_REFRESH_REPORT.md.

# Changelog

## 1.10.0-rc.1 — 2026-12-03 (unreleased; NOT READY)

- Release-only version alignment across backend, React, Agent, Tray, Android code12, installer and runtime manifest; stable application identifiers retained.
- NuGet win-x64 lockfiles, SDK pin, official Gradle archive SHA256 and version/lock validation.
- Unified candidate build delegates existing tested scripts; final actual APK/signature metadata, source provenance and SHA256 verification.
- Windows pull-request verification and explicit manual candidate workflow; no release/tag/push publication.
- Public README, English/Vietnamese release notes, build report and owner-operated publication checklist.
- No remediation of RA-101-001–004; no stable release, production signing, clean-machine or physical Wi-Fi/failover approval.

## 1.10.0-rc — 2026-12-03 (unreleased)

- Six-state cached capability registry; real zero versus missing readings; optional manufacturer-gated G-Helper integration.
- Native Host setup/dependency guidance and local-owner application discovery/approval with atomic revision-checked writes.
- Generic new-layout Coding, Meeting, Entertainment and System Monitoring templates; existing layouts preserved.
- Automatic unpaired Controller setup, explicit persisted disconnect/reconnect and replacement-Host pairing.
- Native endpoint hints/client caches scoped to the intended Host, preserving hostname/SPKI verification.
- WebView 111+ product baseline guidance; API24 declaration/API36 target; applicationId unchanged, versionCode11.
- Backed-up schema-v2 configuration migration and Windows11 x64 candidate packaging.
- Runtime manifest, license evidence, CycloneDX inventory and user/developer/security documentation.

Internal evaluation only. Signing, license clearance, independent security re-audit and physical compatibility gates remain open. Next phase: 10.1.

## 1.9.2-rc — Phase 9.2

Owner-approved protocol-v2 pairing, SPKI identity, rotating credentials, permission profiles, revocation, private-adapter LAN admission and Agent-owned selected-device USB restoration. Source checkpoint `da74c37` was pushed before Phase 10. See docs/PHASE92_REPORT.md.
