# Current candidate — English/Vietnamese UI, 1.10.0-rc.4

2026-12-04: full build PASS (backend59/Agent60/Tray9/frontend43/Playwright27; Android12 JVM tests per variant). Exact ZIP protocol/lifecycle smoke and packaged Tray18 locale assertions/eight form contracts PASS. Installer/APK installation and physical transport remain NOT PERFORMED. Windows installer unsigned; debug APK test-signed; release APK unsigned/non-installable. Actual artifact hashes/signatures and source provenance: [LOCALIZATION_REPORT.md](LOCALIZATION_REPORT.md). Public release NOT READY: independent Spring maintenance review, physical/clean lifecycle, production signing and license/native obligations remain open. Previous candidate reports below are historical. No commit/push/install/publication.

---
# Current build — 1.10.0-rc.3 Windows Host/mobile candidate

2026-12-03: full build PASS, backend59/Agent60/Tray9/Vitest39/Playwright24, Android12 JVM tests per debug/release variant; frontend lint/strict TS, production assets, Android assemblies and Inno compiler PASS. Exact ZIP health/web/TLS/owner-pending-approval/SSE/revoke/restart/identity/shutdown smoke PASS; eight form contracts PASS on its actual Tray DLL. Installer is unsigned, debug APK test-signed, release APK unsigned/non-installable. No actual installer/APK install or physical transport smoke. Actual metadata: dist/release/1.10.0-rc.3/release-manifest.json; complete report: WINDOWS_HOST_UX_REPORT.md. NOT READY remains.

---

# Phase 11 — candidate build report

**Subsequent resume:** [PHASE11_RESUME_REPORT.md](PHASE11_RESUME_REPORT.md) records source maintenance fixes and dependency patches after this build. Artifact paths/hashes/results below remain historical and unchanged; they do not contain those fixes. No replacement installer/APK or newly signed release was created. Current release decision stays NOT READY.

**NOT READY.** Phase10.1 pushed as14f6c14be206ff930fd7d326c071f549ecd1228b. Phase11 prepares1.10.0-rc.1 only, no stable release. Actual observations are appended after execution; this recipe alone does not establish a successful build or close any finding.

## Recipe

PowerShell7.4+, Java21, Maven3.9.x, Node22+ (validated24), .NET SDK10.0.404, Android Platform36/Build Tools36/Platform Tools, approved Inno compiler. Run `./scripts/check-release-version.ps1`, then `./scripts/build-release.ps1 -IsccPath <approved-ISCC.exe>`. Wrapper validates prerequisites, version alignment, npm direct lock alignment, four .NET locked graphs and official Gradle8.14.3 archive checksum; snapshots sanitized source; delegates existing build.ps1 without skip/reuse; compiles installer; verifies actual APK metadata/signatures and private paths; creates manifest/SHA256.

Output `dist/release/1.10.0-rc.1` must be new; old candidates are never silently overwritten/deleted. Manifest records baseline commit, source-state/hash, environment/timestamps/commands and actual artifact bytes/hashes/signatures/gates. Dirty snapshot is not labelled clean commit. Re-finalize after authorized signing/repackaging; SHA256SUMS covers manifest/files and excludes itself, manifest does not hash itself. No byte-for-byte reproducibility was demonstrated.

NuGet locks pin resolved win-x64 graphs, npm ci uses its lock. Maven/Gradle do not have comprehensive dependency locking/verification here: exact direct declarations, wrapper checksum and resolved inventory aid provenance but do not prove every transitive artifact frozen. Current dependency advisory triage remains RA-101-003. New CI configuration is locally reviewed, remote execution not claimed.

## Exact-final-artifact smoke

No authorized clean Windows VM/secondPC or production signing credentials are available. Do not execute installer on working machine or install unsigned APK. Exact installer GUI/install/upgrade/uninstall/logon and new Android install/pair/Wi-Fi/USB/failover/controls are NOT PERFORMED unless separately recorded against exact hashes. Historical native/protocol/volume readbacks do not certify new packages. Keep real data intact; follow PHYSICAL_TEST_GUIDE_VI.md for future authorized tests.

## Actual final run — 2026-12-03

Final source snapshot: `P:/DevDeck/.tools/phase11-source-c6cbebe91d7e446b9288a547cdd7399f`,765 input files. Baseline14f6c14be206ff930fd7d326c071f549ecd1228b **plus uncommitted Phase11 inputs**, not a clean commit. Source-manifest SHA256 `53b9ddaec1f5e8a2cfcf97767ba82210d5c41bbda63a9b4ee9f410e180563a69`. Final build log (private): `.tools/phase11-build-67386b3e178346a095be28ecf25c0261.log`; orchestration `.tools/phase11-final-pipeline.log`. First successful build was preserved under ignored `.tools/phase11-first-candidate` after stale API/SBOM version review; full tests/packaging were repeated. Only the final outputs below are candidates.

Environment: Windows build26300 x64 ordinary interactive user; Java21.0.11, Maven3.9.11, Node24.16.0, .NET SDK10.0.404/runtimes10.0.15, PowerShell7.6.9, Gradle8.14.3, SDK/Build Tools36, Inno7.1.1. Use generated manifest for exact machine-observed tool strings. Restricted-runner Mockito used matching cached5.17.0 javaagent/forkCount0; no test skip/reuse. NuGet restore stayed locked. External caches reused. No exact two-build reproducibility claim (the first and last inputs intentionally differ).

| Required check | Actual final outcome |
| --- | --- |
| Version/lock/release guards | PASS; wrong component version/code downgrade and checksum/path tampering rejected |
| Frontend ESLint / strict TS / production Vite | PASS |
| Vitest / Playwright |37 /21 PASS;640×360,800×360,360×640 |
| Backend clean verify / JAR |58 PASS; runtime application property and actual packaged API report1.10.0-rc.1 |
| Agent / Tray Release tests and win-x64 publish |47 /9 PASS; version1.10.0-rc.1 / assembly1.10.0.0 |
| Lifecycle, independent identity/renewal/DACL, migration, guarded uninstall scripts | PASS in disposable profiles/mocks, not actual installer/logon acceptance |
| Android JVM tests |12 debug and12 release PASS; one retained arithmetic scaffold per variant |
| Android assembleDebug/debugAndroidTest/assembleRelease | PASS; applicationId com.devdeck.app, code12, minAPI24/target36 |
| Inno installer compile | PASS; no installer executed |
| Final APK metadata/assets/TLS configuration | PASS; release cleartext=false, no debug flag/server.url, assets and notices bundled |
| Signatures | Debug APK verifies as test identity; release APK unsigned/not installable; installer Authenticode NotSigned |
| Final portable ZIP smoke | PASS for exact ZIP checksum below: health, bundled Spring web, TLS/pending owner approval, scoped browser grants, real flat SSE/revoke, API/SBOM versions, restart, identity retention, owned shutdown |
| Exact installer / Android install and physical transport switching | NOT PERFORMED |
| CI YAML/permissions/triggers | Parser/static checks PASS; remote workflow NOT RUN, no artifact uploaded |
| Security/product acceptance | NOT READY; RA-101-001–004 and mandatory gates remain open |

Final portable smoke uses new ignored profile and19880/19865/19844/19843, no LAN/selected phone/control operation. It is not a GUI installer, signed Android, physical route or full hardware test. Phase10.1's extra real display-provider failure remains unresolved; baseline passes do not bypass or erase it. No new physical phone instrumentation/controls were run in Phase11.

## Actual files and SHA-256

Root **`P:/DevDeck/dist/release/1.10.0-rc.1`**. All files exist; versions remain candidate. Metadata/SHA index are regenerated after post-build sidecar reports; binary bytes are unchanged. Final build-input source hashes identify pre-result documentation; current outcome reports/notes are sidecars, not a claim binaries were rebuilt from later reports.

| File | Bytes | SHA-256 / signing |
| --- | --- | --- |
| DEVDECK-Setup-v1.10.0-rc.1.exe |36,398,090 |`1e98623ec8cb2a56c8e24f07a1903bedbe9ed2dab182fe0288d060890edba621` — NotSigned |
| DEVDECK-1.10.0-rc.1-release-unsigned.apk |4,564,323 |`a94c7905903ed88b527244cd21ee3b8e8fa1aecd4bbc40e1922ae07775fcdf93` — unsigned, not installable |
| DEVDECK-1.10.0-rc.1-debug.apk |5,839,535 |`8e82b69eccc017990de3bedd58a80daa773d76a74eebeb81bfb5fb81ce8c2e30` — verified test signer |
| DEVDECK-1.10.0-rc.1-windows.zip |36,520,377 |`95591512a42e42156d52343553266aa27e41c1b0ca32ec7e6b4d84451e20adac` — portable candidate; exact smoke PASS |

Also present: release-manifest.json, SHA256SUMS.txt, RELEASE_NOTES.md, THIRD_PARTY_NOTICES.md, runtime-dependencies.json, dependency-inventory.json, sbom.cdx.json, source-manifest.json, build-results.json and package-review.json. Final report is copied as a sidecar. Never replace an artifact then reuse this table: re-finalize/signature-check/smoke and update actual hashes.

## Security, performance and owner decisions

Fresh npm and NuGet/Tray vulnerability scans exit0 and report no vulnerable packages in their scanned scopes. Fresh Maven/Android OSV144 coordinate queries /zero errors still match21 IDs/five packages, identical to Phase10.1: RA-101-003 OPEN, not21 proven exploits. Dependency definitions/locks are unchanged between first/last builds; evidence ties scans to final inputs. Package700-file limited pattern scan has no finding. Reachable history10 commits/1038 blobs finds only the disclosed historical personal-directory example in audit/phase9/README.md; no credential/private-key pattern match, not proof of absence. No secret values printed, no rotation/history rewrite invented/performed.

Pairing/credential/TLS/revocation existing boundaries pass the final portable protocol smoke. Owner consent, hostname/SPKI/Keystore and private LAN limits are preserved; Wi-Fi/DHCP/phone UI remain physical gaps. Agent stays loopback; fixture shutdown did not change other processes/mappings. Fresh package performance was **not benchmarked**. Historical Phase10.1 standby0.336%/active0.425%,299.87–315.34MiB privateWS, loopback p50/p95/p99=3.6534/4.8275/10.5288ms exclude Tray and are not physical USB/Wi-Fi/long-stability evidence.

Runtime dependencies external: Java21 x64, ASP.NET Core10, Desktop10, PowerShell7.4+; optional official ADB/drivers/G-Helper. Project license is owner-pending: MIT permits broad reuse with attribution, Apache-2.0 adds explicit patent/NOTICE provisions; neither was selected/applied. Mono/native/MPL/LGPL clearance/corresponding-source obligations and legitimate release signing are blockers, not legal opinions. Current Android distribution requirements linked in RELEASE_GUIDE.md need owner/channel/region verification.

Recommendation only: tag `v1.10.0-rc.1`, title `DEVDECK v1.10.0-rc.1 — Evaluation Candidate (NOT READY)`, never First Stable. Owner must close gates, authorize reviewed commit/signatures/tag, rebuild clean and validate exact final signed bytes, review draft/pre-release assets, then separately approve Publish per PUBLICATION_CHECKLIST.md. No Phase11 commit/push, tag, GitHub release/upload or visibility change was performed. **Final status: NOT READY.**

## Open distribution gates

Four findings: benchmark auth, task ownership, runtime advisories, actual display UInt32 overflow. Physical acceptance, authorized signing, owner license, Mono/native/MPL/LGPL clearance, clean installation and longer all-component performance remain open. External Java21/ASP.NET Core10/Desktop10/PowerShell7.4+ required; official ADB/drivers optional. Unsigned Windows files may trigger reputation/security warnings; never disable SmartScreen/security to suppress them. No upload/tag/publication or signing identity generation.
