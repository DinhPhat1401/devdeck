# Phase 10.1 — final acceptance report

2026-12-03. Audited revision `637ddeb036d08d19b969a2c1c5d3a87ab9317895`. **NOT READY.** Phase10 was pushed at the owner's explicit request; Phase10.1 audit changes are uncommitted and unpushed. No product fixes or deployment occurred.

## Actual build and test results

| Verification | Result |
| --- | --- |
| Backend clean verify / package | PASS,58 baseline tests |
| Windows Agent Release tests / win-x64 publish | PASS,47 baseline tests |
| Native Tray tests / win-x64 publish | PASS,9 tests |
| Frontend ESLint / strict TypeScript / production Vite | PASS |
| Vitest / Playwright | PASS,37 /21;640×360,800×360,360×640 |
| Android Gradle JVM | PASS,12 per debug and release variant; one arithmetic scaffold included |
| Android assembleDebug / debugAndroidTest / assembleRelease | PASS |
| Inno installer compilation | PASS; not installed |
| Lifecycle / identity+renewal+DACL / migration / guarded uninstall scripts | PASS in isolated profiles/mocks |
| Supplemental adversarial backend | PASS,5 tests |
| Existing-install physical native instrumentation | PASS,6 tests; no installation or real data wipe |
| Live TLS/two-stream revoke/cleanup | PASS, scoped loopback;121ms observed revoked close |
| Packaged start/restart/stop and selected tunnel recovery | PASS; disposable profile, actual bundled web served by Spring |
| Supplemental real display-provider assertion | **FAIL,1**; UInt32 INTERNAL overflow, RA-101-004 |

Exact commands, source manifest, local raw-log references and sanitized results: [audit index](../audit/phase101/README.md). No Node/dev server was required for the packaged runtime smoke. Build provenance is a current-source snapshot, not a claim of reproducible installer bytes or clean-OS acceptance.

## Hardware and transport

User authorized safe master volume/mute/brightness followed by restoration. Actual volume100→99 and mute false→true readbacks passed; restoration100/false passed. Display discovery returned503 and no brightness write was dispatched. WMI reference brightness68 was read only. Monitoring compares actual OSHI/CIM data; total RAM16788467712 bytes matches; CPU/free-memory windows differ and no precision calibration is claimed. Sensor/GPU/fan/clock/power independent references, disk activity and dGPU residency are unverified or not exposed; absence is not measured zero.

Selected-phone USB/native trust, refresh/revoke and mapping recovery were tested. Physical Wi-Fi/DHCP, Wi-Fi-off USB-only scenario, cable unplug/restore, hubs/multiple phones, Android lifecycle/UI, sleep/resume and actual Windows logon remain open. Existing APK native eight DEX files match the fresh debug build, but bundled JS/CSS/index differ; six instrumentation passes cannot certify the fresh web UI. No APK was installed/uninstalled under this verification-only scope. No clean VM or second PC was available.

## Performance (limited production sample)

Three components only: backend, Agent, supervisor; Tray excluded. Average CPU STANDBY0.336%, ECO0.529%, ACTIVE0.425%, PAUSED0.129%. Private working set299.87–315.34MiB, three processes. One startup7042ms. Windows HTTP loopback RTT30 samples p50/p95/p99=3.6534/4.8275/10.5288ms;20 harmless ACK samples=3.7526/4.8704/6.684ms. **These are not physical USB/Wi-Fi measurements.** ECO soak183.92sec /36 samples shows heap/Agent growth and is too short to establish a leak or long-term stability. Physical failover, battery, IDE workload, disk writes, dGPU and long soak remain unverified. See [BENCHMARK.md](BENCHMARK.md).

## Findings and release conditions

Ten original findings are VERIFIED_FIXED in their scoped software tests; AUD-006 remains NOT_PHYSICALLY_VERIFIED. Four new findings: obsolete benchmark credential (MEDIUM), unverified task ownership (MEDIUM), runtime dependency advisory triage (HIGH), actual display connector overflow (HIGH).21 advisory IDs match five resolved JVM packages; they are not21 proven exploitable product bugs. No fully secure claim is made. See [re-audit](FINAL_REAUDIT.md), [security](FINAL_SECURITY_VALIDATION.md), [13 gates](RELEASE_GATE_REPORT.md) and [targeted plan](REMEDIATION_PLAN.md).

## Actual candidate artifacts

Absolute root: `P:/DevDeck/dist/phase101`. Evaluation only; **do not distribute as an approved release**. SHA-256 verifies bytes, not trust/signing or acceptance. Full hashes also in `SHA256SUMS.txt` and [artifact evidence](../audit/phase101/evidence/artifacts.json).

| File | Signing / SHA-256 |
| --- | --- |
| DEVDECK-1.10.0-rc-windows.zip | ZIP, no signing claim; `4ABF6FC743B7272574771A0A31B61AAA05ED57D15DC5A91C75208B9279223511` |
| DEVDECK-Setup-v1.10.0-rc.exe | Authenticode NotSigned; `1B86C23EE52968EAF07E015567B1BE78D2F4281C370A8D82E91531F822611948` |
| DEVDECK-1.10.0-rc-debug.apk | Existing debug test signer verifies; `8ED4DA5BCF0D3EEC04E097253914D66CE2FFEC0ABAF0DCFEBF212F2B62F624EE` |
| DEVDECK-1.10.0-rc-release-unsigned.apk | Unsigned, not directly installable; `E99CF828A053ADCDC041001579CA12CD051306F4331EB9D5BF92191F2FD26D26` |

Runtime dependency manifest, third-party notices and resolved SBOM are copied beside candidates and included in Windows packaging. Java21, ASP.NET Core10, .NET Desktop10 and PowerShell7.4+ remain external; optional official ADB/drivers are not bundled. No legitimate release signing credentials or owner project-license choice was supplied. Mono/native/MPL/LGPL redistribution clearance is incomplete. No signing identity, license, public repository visibility or release upload was invented.

Required physical work is split into nine batches in [PHYSICAL_TEST_GUIDE_VI.md](PHYSICAL_TEST_GUIDE_VI.md). Complete controlled remediation and affected re-verification before reconsidering release or Phase11.
