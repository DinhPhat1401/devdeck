# Phase 10.1 — independent final re-audit

Date: 2026-12-03. Decision: **NOT READY**. Audited product revision: `637ddeb036d08d19b969a2c1c5d3a87ab9317895`, pushed to origin/main at the owner's explicit request before this audit. The worktree was clean after restoring the history scanner's self-generated evidence update. This audit adds harnesses/evidence/documentation only; no product remediation, commit, publication or Phase11 work is included.

## Scope and method

Read AGENTS.md, Phase9 original findings/reproductions, Phase9.1 remediation and regression tests, Phase9.2 pairing/transport/lifecycle implementation, Phase10 distribution/configuration work, architecture, threat model, API, installation, compatibility and release records. Earlier reports are historical inputs, not independent proof for this revision. Changes since Phase9 include flat SSE, slider generation fencing, ambiguous command outcomes, active-stream revocation, native credential/pairing protocol-v2, owner permissions, ADB mapping ownership, approved LAN, independent identities, setup and packaging. These boundaries were reviewed and exercised again.

The original development laptop is Windows11 Home Single Language build26300 x64, ordinary interactive user (administrator=false). Toolchain: Java21.0.11, Node24.16.0, .NET SDK10.0.404 / runtimes10.0.15, Gradle8.14.3, Android SDK36, Inno7.1.1. One previously operator-selected Xiaomi2109119DG was available. There was no authorized clean Windows VM, second PC, second Android version/tablet or independent network. Workspace profiles and source snapshots are not clean-machine installation evidence.

Fresh product artifacts were built from the source manifest of the audited revision before adding supplemental tests to the disposable snapshot. External caches/toolchains were reused; a full offline or byte-for-byte two-build reproducibility claim is not made. Product versions remain1.10.0-rc, Android code11. New reports are outside the already built artifacts; their bundled Phase10 documentation is therefore historical and must not be mistaken for this audit's approval.

## Previous findings

| ID | Original severity / component | Classification | Fresh evidence and limits |
| --- | --- | --- | --- |
| AUD-001 | HIGH / SSE schema | VERIFIED_FIXED | Flat producer/parser suites, real authenticated streams and native forwarding; old nested fixture is obsolete after the coordinated schema fix |
| AUD-002 | MEDIUM / LHM taxonomy | VERIFIED_FIXED | Original two pinned reflection assertions and multi-GPU/unit conversion tests pass; physical sensor accuracy/residency not established |
| AUD-003 | MEDIUM / delayed sliders | VERIFIED_FIXED | DOM debounce/generation cancellation and transport lifecycle tests pass; cable removal during a real slider drag remains untested |
| AUD-004 | MEDIUM / uncertain macro result | VERIFIED_FIXED | Original lost-acknowledgement UNKNOWN assertion retained; typed unknown/dedup/continuation tests pass; no real disruptive macro |
| AUD-005 | MEDIUM / SSE revocation | VERIFIED_FIXED | Concurrency tests plus fresh two-client TLS streams; A closed121ms after revoke while B continued; no universal latency guarantee |
| AUD-006 | MEDIUM / logon tray action | NOT_PHYSICALLY_VERIFIED | Correct interactive limited-user action passes mocks; no real logon; independent task-ownership finding RA-101-002 |
| AUD-007 | MEDIUM / stale runtime status | VERIFIED_FIXED | PID/session/start/path/freshness tests and packaged lifecycle pass; GUI/sleep/crash behavior remains unverified |
| AUD-008 | HIGH / npm archive dependency | VERIFIED_FIXED | tar8.0.5, extraction regression and fresh npm audit exit0; JVM findings below are separate |
| AUD-009 | LOW / API defaults | VERIFIED_FIXED |10000 default and separate TLS ports reviewed; new isolated custom-port startup works |
| AUD-010 | MEDIUM / Android evidence | VERIFIED_FIXED | Correct package,12 JVM tests per variant (one retained scaffold), six existing-install instrumentation checks; limited physical scope |
| AUD-011 | LOW / production URL defaults | VERIFIED_FIXED | HTTPS provisioning/defaults and release cleartext rejection verified; unsigned release APK not installed |

VERIFIED_FIXED here applies to each original defect's software scope, not blanket physical certification. Machine-readable statuses: [previous-findings.json](../audit/phase101/evidence/previous-findings.json).

## New confirmed findings

| ID / severity | Evidence / effect | Required controlled remediation |
| --- | --- | --- |
| RA-101-001 MEDIUM | `scripts/benchmark-host.ps1:16` sends the obsolete protected static browser secret; actual production diagnostics401, short-lived grant200 | Acquire bounded owner-issued loopback browser grant; retain preference restoration; production regression test |
| RA-101-002 MEDIUM | `scripts/autostart.ps1:20` removes the reserved task name without inspecting its existing action/principal. Non-destructive mock targets a foreign-action task; no real task changed | Validate ownership before remove/enable/disable/forced replacement, fail closed on ambiguity; test foreign/residual installations |
| RA-101-003 HIGH |144 resolved Maven/Gradle queries, zero query errors, five package matches /21 advisory IDs (feed labels7 Critical,6 High,8 Moderate) | Triage exact features/configuration and compatible patched BOM/components; document each exclusion and re-run affected tests; feed matches are not21 proven exploits |
| RA-101-004 HIGH | Actual WMI UInt32 INTERNAL2147483648 overflows `Convert.ToInt32` in `WindowsDisplays.cs:20`; Agent500 / Spring503 before external enumeration. Extra real-provider assertion fails | Preserve signed/unsigned connector values, isolate failed panels, add boundary regressions; then re-test safe brightness with authorization |

Details, evidence and acceptance are in [REMEDIATION_PLAN.md](REMEDIATION_PLAN.md), [findings.json](../audit/phase101/evidence/findings.json). No product fix was applied during verification.

## Verification outcomes

Baseline backend58, Agent47, Tray9, Vitest37, Playwright21 and Android12 JVM tests per debug/release variant pass. ESLint, strict TypeScript and production web/backend/Agent/Tray/debugAPK/releaseAPK/installer builds pass. Supplemental adversarial backend5 pass; existing-phone native instrumentation6 pass; **supplemental actual display-provider test1 fails**. Passing baseline suites do not cancel this newly reproduced defect.

Packaged start/restart/stop, production short browser grants, pending approval, anonymous denial, actual flat SSE and revoke behavior pass with disposable credentials. Live TLS rejects untrusted certificates and wrong hostname; two streams clean up independently. Physical USB/native protocol checks preserve real app data. Physical Wi-Fi, failover, DHCP, GUI/logon, clean installation and update/uninstall are not established.

Approved master volume100→99 and mute false→true were read back through Spring/native provider, then restored to100/false and verified. Display discovery failed before any brightness write. Reference WMI brightness68 was read only. Microphone/per-app volume/media/G-Helper/macros/hotplug/sleep were not authorized or executed. OSHI total RAM matches Windows reference; short asynchronous CPU samples are not a precision calibration. Missing sensor values are not fabricated. No GPU wake/sleep claim is made.

## Evidence and reproducibility

See [audit index and commands](../audit/phase101/README.md), [acceptance](FINAL_ACCEPTANCE_REPORT.md), [security](FINAL_SECURITY_VALIDATION.md), [gates](RELEASE_GATE_REPORT.md), [physical guide](PHYSICAL_TEST_GUIDE_VI.md), [performance](BENCHMARK.md) and [test matrix](TEST_MATRIX.md). Private profiles/raw logs remain ignored under `.tools`; published evidence contains statuses/counts/hashes rather than tokens, serials, provisioning or private endpoints. Tool failures were not relabeled product passes: initial NuGet --no-restore lacked default assets, restricted environment reads needed ordinary-user execution outside the sandbox, and an audit harness syntax error was corrected before the successful repeat.

All audit-owned test stacks were stopped. No real autostart/firewall change, APK installation/uninstallation, history rewrite, signing identity generation, public release or audit push was performed. Release blockers and mandatory physical gaps remain; proceed only to controlled remediation and affected re-verification.
