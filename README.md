# DEVDECK

**Phase10.1 status: NOT READY.** Phase10 was explicitly pushed as637ddeb. Verification-only results, four new findings, physical limits and actual unsigned/test artifact hashes are in [FINAL_ACCEPTANCE_REPORT](docs/FINAL_ACCEPTANCE_REPORT.md) and [RELEASE_GATE_REPORT](docs/RELEASE_GATE_REPORT.md). The Vietnamese [physical test guide](docs/PHYSICAL_TEST_GUIDE_VI.md) contains nine safe batches. Current audit files are uncommitted; no production release is approved.

DEVDECK turns an Android phone into a local touchscreen control dashboard. Two independent products share one monorepo: **DEVDECK Host** (Spring Boot, Windows Agent, native tray/supervisor) and **DEVDECK Controller** (bundled React/Capacitor Android app). No mandatory cloud account or developer server is used.

**1.10.0-rc is an internal evaluation candidate, NOT READY for public distribution.** Signing, source licensing, complete third-party clearance, security remediation and physical compatibility gates remain open. See [release readiness](docs/RELEASE_READINESS.md).

## Users

Read the [Vietnamese quick-start](docs/QUICKSTART_VI.md), [installation guide](docs/INSTALLATION.md), [user guide](docs/USER_GUIDE.md), [pairing](docs/PAIRING.md) and [compatibility matrix](docs/COMPATIBILITY.md).

Host candidate: Windows11 x64, signed-in interactive user, Java21, ASP.NET Core Runtime10, .NET Desktop Runtime10, PowerShell7.4+. External runtimes are deliberately installed from official providers; no development tools, Node/Vite server, source edits or terminal are needed for ordinary use.

Open Windows Tray → Setup / Compatibility, initialize an independent identity, start Host, configure USB or private Wi-Fi explicitly and pair the Controller through a trusted short-lived QR and matching Windows approval. Android declares API24/targets36, but the actual dashboard needs WebView111+. Android14 is the available physical test target; old phones are not certified by minSdk alone. Unsigned release APKs are not directly installable production apps.

USB uses an explicitly selected physical ADB device and authenticated loopback HTTPS. Wi-Fi is opt-in on an approved private adapter with paired TLS identity. Agent8765 and HTTP management/web10000 remain loopback; USB TLS8444 is independent of LAN TLS8443. Never expose these ports or ADB to the Internet.

Hardware is capability-based: no battery, fan/temperature sensor, particular CPU/GPU, monitor count or audio device is assumed. G-Helper remains optional and ASUS-specific controls are hidden on other manufacturers. No EC writes, automatic elevation, driver installation or unsafe hardware tuning is added.

## Developers

Read [development setup](docs/DEVELOPMENT_SETUP.md), [architecture](docs/ARCHITECTURE.md), [API](docs/API.md), [release guide](docs/RELEASE_GUIDE.md), [contribution guide](CONTRIBUTING.md) and [security policy](SECURITY.md).

Repository: backend/, frontend/ (including android/), windows-agent/, scripts/, config/, docs/. Use PowerShell7.4+: `./scripts/setup.ps1`, then `./scripts/dev.ps1`. `./scripts/build.ps1` verifies/packages; `./scripts/build-android.ps1` builds bundled APK variants. These are developer commands; normal users launch the native tray.

[Progress](docs/PROGRESS.md), [Phase10 report](docs/PHASE10_REPORT.md), [test matrix](docs/TEST_MATRIX.md) and [third-party notices](THIRD_PARTY_NOTICES.md) record actual evidence and limits. Phase9.2 was pushed as da74c37; Phase10 as637ddeb. Phase10.1 verification reports are uncommitted. No project source license has been selected by the owner.
