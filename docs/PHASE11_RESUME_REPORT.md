# Phase11 resume — prerequisite remediation

Date: 2026-12-03. **NOT READY.** Current phase remains11, no next phase, commit, push, tag, deployment or publication. Existing uncommitted Phase11 version/build/CI/documentation changes were preserved. The last completed package checkpoint is the earlier1.10.0-rc.1 full build and exact portable ZIP smoke, baseline14f6c14 plus its documented source snapshot. That work was not repeated unchanged.

The first incomplete checkpoint was release-precondition remediation. This resumed work fixes existing defects, not new product features. Earlier audit/build results remain historical, not overwritten or retrospectively changed to PASS. Current source differs from the existing installer/APKs/ZIP: **those artifacts do not contain these fixes**. No fresh distribution artifact was fabricated. Only backend/Agent component builds and an explicit private test overlay were created for affected regression checks.

## Completed source checkpoints

| Finding | Change | Actual verification / scope |
| --- | --- | --- |
| RA-101-001 | Benchmark uses local owner POST to obtain a bounded loopback browser grant, renews near expiry, never uses legacy static browser secret; restoration remains in finally | Mock reuse/renewal/invalid/failure/credential-export guards PASS. Actual patched script completes three forced modes with real diagnostics in a disposable production profile; original preference restored |
| RA-101-002 | Enumerate root Task Scheduler folder with terminating errors, validate exact current installation executable/profile arguments, current user principal, limited interactive logon, single action and allowed working directory before mutation; absent install does not Force |40 foreign/ambiguous mutations rejected; owned/absent/query-failure cases PASS. Existing lifecycle contracts PASS. No actual task registered/removed/enabled/disabled; real logon/installer cleanup remain unverified |
| RA-101-004 | Preserve documented WMI UInt32 or Int32 bit representation; null/unexpected types remain unknown; malformed discovery instance names are skipped |13 boundary cases plus47 existing Agent tests =60 PASS. Actual public GET displays succeeds on target laptop, discovers one internal panel |
| Additional native failure revealed after discovery fix | Managed WmiSetBrightness call can omit output object. Explicit nonzero returned status still rejects; missing output never implies success, actual provider readback must match requested state | First live attempt returned503/NullReferenceException; finally attempted restoration, independent WMI read confirmed original68. After fix, actual public API68→67/readback67→restore68 PASS. No other hardware controls repeated |

Microsoft documents [VideoOutputTechnology as UInt32](https://learn.microsoft.com/en-us/windows/win32/wmicoreprov/wmimonitorconnectionparams) and [WmiSetBrightness return status](https://learn.microsoft.com/en-us/windows/win32/wmicoreprov/wmisetbrightness-method-in-class-wmimonitorbrightnessmethods). This machine's managed provider omitted an output object; the code does not reinterpret every absent return as success. Confirmed state and restoration are measured, not optimistic frontend state. No administrator/driver/EC/power-plan modification.

Evidence: `audit/phase11/resume/live-regression.json`, new DisplayTechnologyTests.cs, scripts/tests/autostart-ownership.tests.ps1 and benchmark-auth.tests.ps1. Physical write authorization is the user's existing explicit safe brightness/readback/restore approval. Only one internal screen was written; audio already verified was not changed again. External displays, microphone, media, G-Helper, real macros, startup/firewall and software installation were not exercised.

## Dependency checkpoint — partially remediated

Keep Boot3.5.16/Java21 and architecture. Verified public Maven Central POMs before selecting compatible patch lines: Jackson BOM2.21.7, Tomcat10.1.59, Log4j2.25.5. Use [Boot's supported override properties](https://docs.spring.io/spring-boot/3.5/appendix/dependency-versions/properties.html); no forced major-framework upgrade or commercial artifact access. Backend clean verify58 tests PASS after patches; one added isolated runtime view-configuration regression PASS. These are58-suite plus1 supplementary test, not a fabricated single59-test full run.

Fresh resolved Maven/Android graph:144 OSV queries, zero query errors. **19 of the original21 IDs no longer match patched versions**. One package still matches two Spring6.2.19 advisory IDs. See `audit/phase11/resume/advisory-triage.json` for every ID and `osv-after-patches.json` for actual queries. No claim that the original21 were all exploitable or that scanners prove security.

| Remaining match | Authoritative prerequisite / current assessment | Gate |
| --- | --- | --- |
| GHSA-j9f9-w8pj-32f8 / CVE-2026-47890 | Vendor LOW (feed previously CRITICAL). Requires view fragments over SSE with attacker-controlled cross-user data. DEVDECK's TelemetryEvents sends typed cached telemetry as JSON, not FragmentsRendering; reviewed producer and existing serialization/protocol regressions retain flat JSON | Version match persists; prerequisite not observed. Review this scoped conclusion independently before release |
| GHSA-pc63-qcmh-9cmg / CVE-2026-47884 | Vendor MEDIUM (feed previously CRITICAL). Requires XsltView and implicit view rendering from a /** mapping. Current context has no XsltView/XsltViewResolver; new runtime regression verifies this. REST DTO/static-resource routes do not introduce that view | Version match persists; current prerequisite absent, not a patched Spring binary |

Primary vendor advisories: [CVE-2026-47890](https://spring.io/security/cve-2026-47890/), [CVE-2026-47884](https://spring.io/security/cve-2026-47884/). Fix6.2.20 is enterprise-only; OSS fix7.0.9 belongs to a different framework line. No commercial credentials/subscription or major migration was authorized. **RA-101-003 remains OPEN_PENDING_INDEPENDENT_REVIEW/maintenance decision**, not an automatic waiver or absolute safety claim. Introducing fragment/XSLT features would require immediate reassessment.

## Dependency notices and packaging integrity

Regenerated inventory/SBOM and actual license texts against the patched Maven graph and unchanged Android/npm graphs:549 components,229 license texts, one missing-license metadata item (Mono.Posix.NETStandard1.0.0). New evidence is under `audit/phase11/resume/dependencies`; earlier Phase10 evidence is retained. Source packages are read from authoritative installed caches/primary POMs, not guessed licenses. MPL/LGPL/native redistribution and owner project-license decisions still require clearance.

Packaging now selects this evidence through config/release.json and rejects notices missing the configured patch versions. Build-release consumes the frozen source snapshot's selected evidence, not mutable workspace metadata. A notices preparation check PASS. This is not a new packaged release or legal approval. Existing1.10.0-rc.1 files/hash/signatures remain intact and historical; never advertise them as containing resumed fixes.

New notices regression rejects stale pre-patch inventory before creating the output, accepts matching inventory/SBOM/notices, and PASS. New ownership/benchmark/notices regression scripts are included in the existing build pipeline; no working component was recreated.

## Regression results and boundaries

- Backend Maven clean verify:58 PASS, package produced at backend/target/backend.jar; new view prerequisite test:1 PASS separately.
- Agent:60/60 PASS, Release win-x64 publish under ignored `.tools/phase11-resume-agent-publish`.
- Autostart ownership/lifecycle and benchmark auth regression scripts PASS; Task Scheduler entirely mocked.
- Actual private test overlay: patched JAR/Agent/scripts on loopback19880/19865/19844/19843, LAN disabled, no phone selected. Benchmark/pref restore, discovery/brightness/readback/restore, TLS/pending-owner-approval/flat SSE/revoke all PASS. Evidence explicitly says PATCHED_TEST_OVERLAY_NOT_RELEASE and includes component hashes.
- Frontend/browser/Android/Tray were not rebuilt/retested unchanged; their prior results stay tied to prior candidate bytes. New notices/source require future candidate packaging and affected exact-artifact validation. No current installer/Android installation is verified.

Private raw logs: `.tools/phase11-resume-backend.log`, `phase11-resume-agent.log`, `phase11-resume-view-test.log`, `phase11-resume-live.log` (first failed control run), `phase11-resume-live-final.log` (successful repeat). Raw profiles/identifiers/tokens remain ignored, not copied to repository evidence.

## First remaining blocked checkpoint

RA-101-003 scoped reachability/maintenance review; legitimate Windows/Android release signing input; explicit project-license selection; Mono/native/MPL/LGPL redistribution clearance; authorized clean Windows VM/second PC; installer/upgrade/uninstall/logon; exact new APK install/UI/update; physical Wi-Fi/USB failover/DHCP/hubs/multiple-device/monitor matrix and longer all-component performance. These are not completed by passing mocks or the private overlay. No authorized clean environment/signing identity/license decision was supplied during this resume.

After these prerequisites and owner decisions, prepare a new candidate from reviewed committed source under a deliberately chosen update version/code, run affected packaging/signature/integrity/physical gates, then separately obtain publication approval. Do not reuse old hashes, silently replace existing artifacts, apply a license, generate release signing keys, commit/push or proceed to the next phase automatically.
