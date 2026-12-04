# Current candidate — English/Vietnamese UI, 1.10.0-rc.4

2026-12-04: full build PASS (backend59/Agent60/Tray9/frontend43/Playwright27; Android12 JVM tests per variant). Exact ZIP protocol/lifecycle smoke and packaged Tray18 locale assertions/eight form contracts PASS. Installer/APK installation and physical transport remain NOT PERFORMED. Windows installer unsigned; debug APK test-signed; release APK unsigned/non-installable. Actual artifact hashes/signatures and source provenance: [LOCALIZATION_REPORT.md](LOCALIZATION_REPORT.md). Public release NOT READY: independent Spring maintenance review, physical/clean lifecycle, production signing and license/native obligations remain open. Previous candidate reports below are historical. No commit/push/install/publication.

---
# Current candidate — native Windows/mobile UX (1.10.0-rc.3)

**NOT READY for public release.** Full source builds/tests, exact portable ZIP protocol/lifecycle smoke and eight packaged native form contracts PASS. Host Overview and all native management surfaces are included with the mobile refresh. See WINDOWS_HOST_UX_REPORT.md for exact artifact paths/hashes/signing/verification scope. Actual installer/APK installation, logon, multi-DPI/high-contrast and physical phone/transport acceptance remain unverified. Independent Spring maintenance review, production signing, project license and native/Mono redistribution gates remain open. No publication, real startup/firewall change or automatic install occurred.

---

# Current UI candidate — 1.10.0-rc.2

**NOT READY.** The resumed remediation is being packaged together with Windows/mobile presentation improvements. See UI_REFRESH_REPORT.md for actual current-build results; older candidates do not establish this checkpoint. Independent advisory review, physical gates, authorized signing, project license and native redistribution obligations remain open.

---

# Current release gate — Phase 11 resumed remediation

**NOT READY.** See [PHASE11_RESUME_REPORT.md](PHASE11_RESUME_REPORT.md). Three source findings have targeted regression evidence (benchmark grant, task ownership, WMI discovery/control); actual internal brightness readback/restoration passes.19 advisory IDs no longer match after compatible patches;2 Spring conditional matches still require independent review/maintenance decision. Source fixes are **not included** in the preserved1.10.0-rc.1 distribution files. Required signing/license/native clearance, clean install/logon, fresh APK and physical connectivity/hardware/stability gates remain open. No next phase, source push, release upload or publication.

---

# Historical release gate — Phase 11 preparation

**NOT READY.** User explicitly authorized candidate/publication preparation despite open Phase10.1 gates; this does not close any gate or authorize stable publication. Phase10.1 audit pushed as14f6c14; Phase11 working source prepares1.10.0-rc.1/code12. See RELEASE_BUILD_REPORT.md, ../RELEASE_NOTES.md and PUBLICATION_CHECKLIST.md. No product fixes, signing identity/license selection, exact installer/Android installation, tag or upload. The four findings, required physical/clean-install/security/licensing/signing acceptance remain open. Builds may produce clearly labelled candidates only.

---

# Historical release gate — Phase 10.1

**NOT READY.** Audited and explicitly pushed Phase10 baseline637ddeb; Phase10.1 verification files remain uncommitted. See [13 gates](RELEASE_GATE_REPORT.md), [acceptance](FINAL_ACCEPTANCE_REPORT.md), [independent re-audit](FINAL_REAUDIT.md) and [security](FINAL_SECURITY_VALIDATION.md). Fresh builds pass but four new findings and mandatory physical/signing/license/install gaps remain. Display discovery fails on the actual laptop; no brightness write was attempted. Do not distribute the unsigned candidates in `dist/phase101` as an approved release. Do not proceed to Phase11 before controlled remediation and affected re-verification.

All older sections below retain historical decisions at their original checkpoints; their uncommitted/source-status statements are historical, not the current Git state.

---

# Historical release gate — Phase 10

**NOT READY FOR PUBLIC DISTRIBUTION / PRODUCTION.** Internal 1.10.0-rc candidates may be built for controlled evaluation; no release is published. Phase9.2 da74c37 was pushed before Phase10, which remains uncommitted.

| Gate | Current decision |
| --- | --- |
| Reproducible local product packaging | Candidate builds/evidence required in PHASE10_REPORT.md; no developer runtime profiles bundled |
| Hardware independence | Provider/capability tests; no universal hardware claim |
| Independent identity/configuration | Isolated UUID/SPKI/DACL/renewal/migration tests; second-PC validation open |
| Windows native first-run/installer lifecycle | Implementation/compilation; clean-VM GUI install/upgrade/uninstall/logon NOT TESTED |
| Android distribution | Stable ID/code11; debug test build and unsigned release only; legitimate release signing unavailable |
| Source license | Owner decision pending; no project LICENSE applied |
| Third-party redistribution | Resolved inventory/notices; Mono.Posix exact terms and embedded native/MPL/LGPL source obligations not fully cleared |
| Security re-audit | Independent protocol-v2 pairing/permissions/discovery/USB re-audit required |
| Physical matrix | One authorized Android14 phone/development laptop; other PCs/Android versions/LAN transitions/hubs/monitors/sleep open |
| Publication | None authorized for Phase10; no upload/public visibility/history rewrite/force-push |

See INSTALLATION.md, RELEASE_GUIDE.md, COMPATIBILITY.md, TEST_MATRIX.md and ../THIRD_PARTY_NOTICES.md. Phase10.1 is the next independent validation checkpoint. Historical decisions below are retained as historical evidence only.

---

# Current release gate — Phase 9.2

**NOT READY FOR PRODUCTION. Independent security re-audit required after the new pairing, credential, permission, discovery and USB lifecycle changes.** Build/test results are evidence for software checks only. Physical LAN/DHCP/failover, sleep/logon, clean installation and signed release gates require separate verification. Historical decisions below do not approve this working tree. See [PAIRING.md](PAIRING.md), [THREAT_MODEL.md](THREAT_MODEL.md) and [PROGRESS.md](PROGRESS.md).

# Phase 9 release readiness

> The Phase9 decision/artifacts below are historical. Consult the Phase9.1 gate update at the end and [REMEDIATION_REPORT.md](REMEDIATION_REPORT.md) for the corrected software baseline; no production release approval is implied.

Date: 2026-12-03. **Final status: NOT READY.** Audited commit `7880e26b785acdcdcb387d1536fb38946bcf7332` plus pre-existing uncommitted changes. No production release was approved or published. Build success is verified; functional/security/physical gates remain open.

## Explicit release gates

| Gate | Result | Evidence / required closure |
| --- | --- | --- |
| A — Build | PASS for compilation/package assembly | backend35, Agent15, frontend21, browser18, Android template1 PASS; TS/lint; Agent/tray publish; both APKs; Inno compile |
| B — Security | FAIL / incomplete verification | AUD-008 High vulnerable build dependency; AUD-005 revoked-stream gap; Java/Android scans and real TLS provisioning tests incomplete |
| C — Core functionality | FAIL | AUD-001 breaks actual streaming metrics; AUD-002 pinned VRAM mapping/units; physical hardware controls unverified |
| D — Connectivity | FAIL / unverified | AUD-003 stale debounced commands; AUD-004 uncertain macro result; real USB/Wi-Fi switching and recovery not verified |
| E — Resources | PARTIAL | resource/lease unit tests pass; no controlled current production CPU/memory/soak/dGPU-residency measurement |
| F — Windows integration | PARTIAL | tray/supervisor compile; AUD-006 logon tray omission and AUD-007 stale status; no current isolated logon/sleep/crash lifecycle run |
| G — Android | PARTIAL | both APKs build; native tests inadequate/obsolete assertion (AUD-010); signed release pairing/lifecycle not executed |
| H — Installation | PARTIAL | unsigned Windows RC compiled; release APK unsigned; no current clean VM upgrade/uninstall matrix; provenance/licensing incomplete |
| I — Physical validation | NOT PHYSICALLY VERIFIED | all94 device/lifecycle scenarios pending in this audit; one authorized ADB inventory is not scenario acceptance |
| J — Documentation | PARTIAL | implementation/security/startup guides present; AUD-009 old API port examples; AUD-011 production pairing defaults HTTP despite native rejection; gaps now explicitly recorded rather than concealed |

## Existing RC artifacts, independently hashed

All paths below are rooted at `P:/DevDeck`. Existing files were preserved. Their historical RC label does not establish correspondence to the present dirty tree or new10000 default.

| Artifact path | Version / signing | SHA-256 |
| --- | --- | --- |
| dist/windows/DEVDECK-1.8.5-rc-windows.zip | 1.8.5-rc ZIP; no installer signing implied | BE87AF914291139CCF5210F442F4F13986D56E6E463E30A94268BFBBBFD2990D |
| dist/installer/DEVDECK-Setup-v1.8.5-rc.exe | 1.8.5-rc; Authenticode NotSigned | 22DD191532DE1D86E38A88196DA8DEBF4973605FDB3C71C85FA61209902B20F2 |
| dist/android/DEVDECK-1.8.5-rc-debug.apk | com.devdeck.app, code9; apksigner verifies v2, one signer; debug identity only | 3E9E516A0F4CC0D926A5760605FF00ABE596B0A81C56800866AA5209E1D6FA63 |
| dist/android/DEVDECK-1.8.5-rc-release-unsigned.apk | com.devdeck.app, code9; apksigner DOES NOT VERIFY, unsigned | 9FFDD66936371D36CEA37C7D5CFA8B0ACEDB4EF6E843C61D9DD48BEE53C50AB7 |

## Isolated Phase 9 rebuild outputs

Built2026-12-03 from the audited source copy using Java21.0.11, Node24.16.0, .NET SDK10.0.404, Gradle8.14.3, SDK36 and Inno7.1.1. They retain the existing version1.8.5-rc. They are **audit outputs**, not remediated releases. Harness tests were added only after the ordinary package build, without rebuilding product artifacts with test fixes.

| Absolute artifact path | SHA-256 |
| --- | --- |
| P:/DevDeck/.tools/phase9-audit/dist/windows/DEVDECK-1.8.5-rc-windows.zip | 962A188E8CF014B45965FBA5FE75D05CB46F68B3C6A8469B8A4AE9CE6AEA938B |
| P:/DevDeck/.tools/phase9-audit/dist/installer/DEVDECK-Setup-v1.8.5-rc.exe | F4F6BA58BFE6C12EDF8EEBDB9E403BA3A2948BA408B61443F48B9DD599E58742 |
| P:/DevDeck/.tools/phase9-audit/dist/android/DEVDECK-1.8.5-rc-debug.apk | AD3E33ADBFFD30AE4D6373F61947FA32778FD60F8169243B7CBB17F6A8BC3382 |
| P:/DevDeck/.tools/phase9-audit/dist/android/DEVDECK-1.8.5-rc-release-unsigned.apk | 980A1EFAAF24F97B5A25B57CF395826AE99A767405B78F355FABE382CA57A7D6 |

Rebuilt Windows staging directory:
`P:/DevDeck/.tools/phase9-audit/dist/windows/DEVDECK-1.8.5-rc-c723a402b3aa4794b66f58398f32f340/`.
It contains backend/devdeck.jar, agent/DevDeck.Agent.dll/exe, tray/DevDeck.Tray.dll/exe, production web assets, configuration templates, scripts, docs and SHA256SUMS.txt. **108 manifest files checked, zero mismatches**. The rebuilt installer is also Authenticode NotSigned; rebuilt release APK also fails signature verification as expected for unsigned output. No production signing credentials were supplied or invented.

Different hashes across old/new artifacts are expected and are not proof of nondeterminism: source changes, bundled web assets, timestamps and signed debug packaging can differ. No two-clean-build byte comparison or clean-commit source provenance assertion is made. Keep hashes/provenance together and assign a new reviewed release identifier after remediation rather than silently replacing an RC of the same version.

## Runtime and distribution prerequisites

Normal Windows use requires Java21 x64, PowerShell7.4+, ASP.NET Core Runtime10 x64, and .NET Desktop Runtime10 x64 for tray. ADB Platform Tools is an external prerequisite for USB; the operator must select and authorize a physical device. Node/Maven/IDEs/frontend dev servers are build prerequisites, not production runtime prerequisites. The optional browser dashboard is served by Spring loopback. USB HTTPS8444 remains separate from optional private LAN HTTPS8443; current development/browser HTTP default10000. Existing runtime JSON and mappings need explicit coordinated migration when changed.

Android minSdk24 is a packaging minimum, not verified compatibility with every Android7/WebView combination. Release APK must be signed with the owner's legitimate protected identity before normal installation/distribution; debug signing is not release approval. Windows unsigned distribution needs an explicitly documented trust strategy. Complete third-party redistribution/compiler-license review before shipping. No Google Play publication or automatic deployment occurred.

## Conditions for reconsideration

Resolve release-blocking AUD-001/002/003/004/005/008 or explicitly approve narrowly bounded policy exceptions with evidence, correct AUD-010, run all suites and native integration tests, complete the critical physical/Windows installer matrix, measure performance on an identified production build, sign legitimate artifacts and verify hashes/provenance. Apply the [Phase9.1 plan](REMEDIATION_PLAN.md). The final project status remains **NOT READY** until those gates are evaluated again.

## Phase 9.1 current gate update — 2026-12-03

Phase9.1: **PASSED WITH LIMITATIONS**. The original Phase9 NOT READY decision above is retained historically; its confirmed software blockers have subsequent scoped fixes. This is not approval to publish a production release.

| Gate | Current evidence / open condition |
| --- | --- |
| A Build | PASS: full isolated pipeline, final45-test backend rebuild,32 frontend/18 E2E,20 Agent/5 tray, both Android variants and installer compile |
| B Security | Fixed reported High build dependency; new requests default-deny; real TLS/SSE/revoke checks pass. Complete Java/Android advisory/license review still open |
| C Core | SSE, sensor mapping, debounce and ambiguity regressions pass. Physical controls/sensor accuracy still pending |
| D Connectivity | Central manager/selected-device boundaries preserved. Real phone USB/Wi-Fi/failover and sleep pending |
| E Resources | Unit/lease tests and tiny before/after sample; no full-process budgets/soak/residency approval |
| F Windows | Native tray builds; lifecycle/unit/task mocks and isolated owned start/stop pass; real logon/crash/sleep unverified |
| G Android | Debug/release/test APKs build;7 native policy tests per variant,3 physical instrumentation tests, offline landscape Home launch pass. Release signing/old Android/full lifecycle pending |
| H Installation | Installer compiles; unsigned Windows/Android release outputs. No clean VM upgrade/uninstall/current task installation |
| I Physical | Defined Xiaomi storage/identity/startup smoke passes; broad hardware/transport matrix remains open |
| J Documentation | Current API/production defaults corrected; report, scoped evidence, limitations and explicit task reinstall action documented |

Current artifacts are isolated in P:/DevDeck/.tools/phase91-release/dist, preserving older dist files. They retain1.8.5-rc and are not a new published release. Final exact paths/SHA256/signing and manifest checks are recorded in audit/phase91/evidence/artifacts.json. Source revision is b9487d7 plus the uncommitted Phase9.1 fixes; no clean-commit or byte-identical reproducibility claim is made. Read [REMEDIATION_REPORT](REMEDIATION_REPORT.md) before interpreting historical artifact hashes above.
