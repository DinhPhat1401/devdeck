# DEVDECK

A local Windows desktop control and hardware monitoring platform with a customizable Android touchscreen Controller. Host: Spring Boot, authenticated loopback Windows Agent, native System Tray and process supervisor in the signed-in user's session. No mandatory cloud account, central service or developer-owned server.

**1.10.0-rc.4 is NOT READY for public distribution.** Phase10.1 was pushed as `14f6c14`; its audited product revision was `637ddeb`. Resumed Phase11 source fixes benchmark auth, task ownership and WMI display control;19 advisory matches are removed,2 conditional Spring matches need review. **Rc.3 packages contain the source fixes and native Windows/mobile UX refresh; exact portable ZIP smoke passes.** Physical acceptance, signing and licensing gates remain; no signed production download is available. See [resume results](docs/PHASE11_RESUME_REPORT.md), [readiness](docs/RELEASE_READINESS.md), [current Host UX/build](docs/WINDOWS_HOST_UX_REPORT.md), [build history](docs/RELEASE_BUILD_REPORT.md) and [publication checklist](docs/PUBLICATION_CHECKLIST.md).

## Features and actual verification

| Implemented area | Verified scope / limitation |
| --- | --- |
| Windows background Host / Tray / startup | Packaged lifecycle and Tray unit tests; isolated native UI preview and eight form contracts pass; real install/logon/activation and clean-machine lifecycle remain unverified |
| Dedicated bundled Android Controller | Browser landscape/portrait tests and one existing Android14 native installation; fresh APK UI/update unverified |
| USB-first / optional Wi-Fi fallback | Selected physical Agent tunnel/native protocol tested; actual Wi-Fi/failover/DHCP/hubs remain open |
| QR pairing / Trusted Devices | Owner approval, permissions, hostname/SPKI, Keystore and live revoke tests; human Wi-Fi pairing still physical |
| Shared real-time monitoring / adaptive resources | OSHI samples, SSE/cache/demand tests; missing sensors stay unavailable; no dGPU-sleep claim |
| Audio / display / media controls | Master volume/mute previously verified; patched source overlay confirms internal brightness68→67→68 via API. Existing distribution still has the old display defect; other controls hardware-dependent/unverified |
| Launcher / Macro Engine / Smart Workspaces | Allowlist, dedup, ambiguous-outcome and owned-process tests; actual disruptive macros not executed |
| Customizable widgets | Typed APIs, versioned validated layouts, Host-scoped caches; no universal old-WebView/touchscreen certification |

[Test matrix](docs/TEST_MATRIX.md), [compatibility](docs/COMPATIBILITY.md), [audit](docs/FINAL_REAUDIT.md), [release notes](RELEASE_NOTES.md) distinguish implementation from physical acceptance. Packaging fixes none of the benchmark-auth, task-ownership, JVM-advisory-triage or display findings.

## Installation

Intended flow **after an approved signed release exists**; current evaluation must use actual candidate paths/hashes/signing status in the build report. Unsigned release APKs are not directly installable.

1. Download the Windows installer from the owner's authenticated release page; verify signature/hash.
2. Install Host in an authorized environment with the documented external runtimes; open Tray → Setup / Compatibility and initialize an independent identity.
3. Download the matching legitimately signed Android APK and follow normal installation prompts. Do not disable Windows/Android protections.
4. Open Pair on Windows, scan the trusted local QR, compare verification values and explicitly approve least-required Controller permissions.
5. For USB, deliberately install official Platform Tools/vendor drivers if required, enable USB debugging, authorize the right PC and explicitly register that physical phone in DEVDECK. Wi-Fi-only needs no ADB.
6. Configure optional TLS Wi-Fi on an approved private adapter or keep USB-only; start the dashboard. Unsupported controls remain unavailable.

[Vietnamese quick-start](docs/QUICKSTART_VI.md), [installation](docs/INSTALLATION.md), [user guide](docs/USER_GUIDE.md), [pairing](docs/PAIRING.md), [troubleshooting](docs/TROUBLESHOOTING.md), [physical guide](docs/PHYSICAL_TEST_GUIDE_VI.md). Normal installed use is designed without terminals/dev tools; exact fresh installer flow still needs independent testing.

## Compatibility

Candidate target Windows11 x64, interactive user; external Java21 x64, ASP.NET Core Runtime10, .NET Desktop Runtime10 and PowerShell7.4+. Runtimes are not bundled. ARM64/x86/older Windows/other OS are outside this installer target. The development laptop is a validation target, not a hardware requirement.

Android stable applicationId `com.devdeck.app`, code12; minAPI24/targetAPI36 declaration, WebView111+ dashboard requirement. Existing Android14 native evidence does not certify older phones/tablets or this fresh APK. The same properly signed APK can be independently paired by each owner without embedded developer IPs.

Battery/fan/temp/GPU/brightness/audio depend on capabilities. Optional G-Helper only applies to detected compatible ASUS integration; no utility installation/elevation/EC writes. USB needs explicitly selected authorized physical ADB transport, no root or wireless debugging.

## Architecture

```mermaid
flowchart LR
  A[Android: React / Capacitor / Kotlin] --> U[USB: selected ADB reverse + HTTPS]
  A --> W[Optional private Wi-Fi: authenticated HTTPS]
  U --> B[Spring Boot: REST / shared SSE / permissions / macros]
  W --> B
  O[Windows Tray: local owner / lifecycle] --> B
  B --> I[Authenticated Agent: 127.0.0.1 only]
  I --> P[Windows audio / displays / media / telemetry providers]
  P --> H[Supported hardware / optional vendor integration]
```

One central native connection manager chooses a route, suspends commands during switching and stops the old stream. Browser management10000 / Agent8765 bind loopback; USB TLS8444 is independent of optional LAN TLS8443. Never expose ADB/control ports publicly. A global reverse mapping cannot attribute an exact HTTP client to a physical phone.

## Development

Monorepo: `backend/`, `frontend/` (with `android/`), `windows-agent/`, `scripts/`, `config/`, `docs/`, `audit/`. Build prerequisites: Java21/Maven3.9.x, Node22+ (validated24), .NET SDK10.0.404, PowerShell7.4+, Android SDK36/Build Tools36/Platform Tools, approved Inno compiler for installer. None of the SDKs/Node/dev server is required for ordinary Host runtime.

```powershell
./scripts/setup.ps1
./scripts/dev.ps1
./scripts/check-release-version.ps1
./scripts/build.ps1
./scripts/build-release.ps1 -IsccPath <approved-ISCC.exe>
```

Builds include frontend lint/TS/unit/Playwright640×360/800×360/360×640, backend verify, Agent/Tray tests/publish, disposable lifecycle/identity/migration/uninstall tests and Gradle JVM/debug/release builds. Candidate wrapper validates versions/locks, snapshots inputs, delegates existing builds without skips, verifies actual metadata/signatures, creates manifest/SHA256 under `dist/release/1.10.0-rc.3`. Dirty snapshots are recorded honestly; bit-for-bit reproducibility is not claimed.

Read [development setup](docs/DEVELOPMENT_SETUP.md), [release guide](docs/RELEASE_GUIDE.md), [contributing](CONTRIBUTING.md), [API](docs/API.md), [architecture](docs/ARCHITECTURE.md). Windows CI software checks do not replace hardware tests. Only explicit workflow_dispatch may retain candidate workflow artifacts; no automatic release/tag publication.

## Security and licensing

Pairing requires Windows-local owner approval; credentials are device-scoped, Android native secrets use Keystore. Preserve TLS hostname/SPKI; discovery is an untrusted hint. LAN is opt-in/private; owner administration remains loopback; Trusted Devices revokes devices. Never replay ambiguous effects or lower TLS/permissions to make connectivity work. [Security policy](SECURITY.md), [threat model](docs/THREAT_MODEL.md), [validation](docs/FINAL_SECURITY_VALIDATION.md).

No project license has been approved/applied; a public repository alone does not grant broad open-source reuse rights. MIT/Apache-2.0 options need owner review. [Third-party notices](THIRD_PARTY_NOTICES.md), inventory and SBOM accompany candidates, but Mono/native/MPL/LGPL clearance remains blocked. No absolute security, universal compatibility or legal clearance is claimed. Phase11 has not changed visibility, created a tag or published a release.


## UI language

Choose English or Tiếng Việt in Windows Host/Setup/Tray, or dashboard/Android Settings / Connection. Technical terms and user-defined names remain unchanged; the preference stays local and does not restart transport or telemetry. See [language usage](docs/LOCALIZATION.md) and [actual candidate verification](docs/LOCALIZATION_REPORT.md). Earlier rc.3 evidence remains historical.
