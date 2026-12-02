# Phase 9.1 audit remediation and regression validation

Date: 2026-12-03 (Asia/Saigon). Phase result: **PASSED WITH LIMITATIONS**. Baseline: `b9487d76cef35c43a0340110791be5c0d8309c12`; the working tree was clean at the start. No commit, push, publication, installation of Windows startup tasks or production security relaxation was performed. Phase 9 findings and evidence remain unchanged in `audit/phase9/`; this report records subsequent remediation, not a rewrite of historical results.

## Scope and confirmation

All required audit inputs were present and reviewed. All eleven reported defects still applied to the baseline. Original severities: **0 Critical, 2 High, 7 Medium, 2 Low**. No false-positive finding was identified. No backend migration, Electron, new infrastructure, discovery/pairing redesign or Phase 9.2 feature was introduced.

The existing layered Java/React/Windows Agent/Capacitor architecture, local allowlists, authenticated loopback boundary, USB-first connection manager, TLS pinning, resource policies and JSON persistence were retained. Tests use fake providers only in test code; production hardware providers were not replaced with mock implementations.

## Finding-by-finding closure

VERIFIED below refers to the specified software regression evidence. It does not certify every hardware-dependent behavior of the component. Physical limitations are stated separately.

| ID / original severity | Confirmed root cause | Modified implementation | Solution | Regression evidence and status | Remaining limitation |
| --- | --- | --- | --- | --- | --- |
| AUD-008 / HIGH | Capacitor CLI8.6.3 required vulnerable tar7.5.x | frontend/package.json, package-lock.json | scoped override tar8.0.5; exact Capacitor versions; Node22+ build requirement | VERIFIED: npm ci/audit exit0, actual Capacitor Android-template extraction test, cap sync and both APK variants | this is npm/build dependency clearance, not all-ecosystem security certification |
| AUD-001 / HIGH | Spring serialized Snapshot(info,metrics), clients consumed Metrics | TelemetryEvents.java; frontend/api.ts; monitor/telemetryContract.ts; shared contracts fixture | publish flat Metrics v1, matching REST data; validate browser/native payload before cache updates | VERIFIED: shared Java serialization fixture, actual authenticated MockMvc SSE, browser/native production-parser tests, real release HTTP stream | physical USB/Wi-Fi stream delivery and failover remain unverified |
| AUD-003 / MEDIUM | debounce survived disable/generation/session change | frontend/features/Hardware.tsx | reset scoped slider instance on disable/scope change; cancel timers; check current generation/session/native readiness before dispatch | VERIFIED: real DOM fake-timer tests cover350ms coalescing, switch, disable/unmount and no reconnect replay; existing control E2E passes | real cable/device-switch timing and hardware writes not performed |
| AUD-004 / MEDIUM | all action exceptions became FAILED; transport lost dispatch certainty | WindowsAgentClient.java; MacroEngine.java; MacroActions.java; Kotlin HTTP client | typed Agent outcome; known pre-dispatch/read/rejection failure distinguished from possibly executed writes; uncertain steps stop as UNKNOWN even with continueOnError; native implicit HTTP retry disabled | VERIFIED: original macro UNKNOWN assertion promoted unchanged, continuation/dedup test, real fake-HTTP-server lost-response POST accepted once, refusal/400/read failures | real non-idempotent hardware response-loss injection not performed; no exactly-once guarantee across restart |
| AUD-005 / MEDIUM | open streams had no owner/revoke hook; registration could race revoke | DeviceCredentialStore.java; SystemController.java; TelemetryEvents.java; DeviceSecurity.java | synchronous device-scoped close; durable revoke rollback on write error; registration/revocation fence; cleanup outside the global authentication lock; narrowly scoped authenticated SSE terminal ASYNC completion | VERIFIED: authenticated revoke test,20 concurrent registration/revoke interleavings, slow cleanup does not block other authentication, new requests rejected, real release stream completes cleanly and new request returns401 | bytes sent before revoke cannot be recalled; slow-client/large-client soak remains pending |
| AUD-002 / MEDIUM | wrong pinned LHM sensor taxonomy and units | Agent/HardwareTelemetry.cs | accept Data/SmallData used-memory sensors; emit unchanged values with GiB/MiB; do not present free/total as usage | VERIFIED: original two audit assertions plus NVIDIA/Intel/AMD used/free/total/unit regressions; no GPU queried by tests | actual GPU readings, residency and vendor-specific sensors NOT PHYSICALLY VERIFIED |
| AUD-010 / MEDIUM | obsolete app-ID assertion and placeholder-only native coverage | Android instrumentation ID test, ConnectionSecurity.kt/tests, test certificates, isolated Keystore test, Gradle/build wiring | correct app ID; exercise actual URL/pin/certificate/epoch policy; make encrypted-store testable with isolated preference/key aliases; release native HTTP clients at destruction; serialize stream start/stop/creation | VERIFIED:7 native JVM tests in debug and release, plus3 physical instrumentation tests on the selected Xiaomi; public test certificates contain no private keys | actual network-specific TLS routing, hostname rejection on phone, Activity/background/window overrides and API24 handset remain pending |
| AUD-006 / MEDIUM | scheduled task started supervisor without tray | scripts/autostart.ps1; Tray/Program.cs | task launches interactive limited-user tray with --autostart/data root; tray delegates to existing supervisor and retains single-instance behavior | FIXED: mock Task Scheduler action/principal/retry regression and tray Release build pass | real logon task setup was not executed; existing tasks require an explicit reinstall action; NOT_PHYSICALLY_VERIFIED |
| AUD-007 / MEDIUM | tray trusted an undated file without checking process identity | Tray/RuntimeState.cs, Program.cs; scripts/start.ps1 | validate fresh timestamp and manager/backend/Agent PID/session/start time/path; report unavailable/degraded when stale/dead; heartbeat stays bounded at about8seconds | VERIFIED:5 tray tests cover live/stale/future state, partial/dead ownership and real process identity mismatch; isolated supervisor startup/shutdown passes | real tray crash/sleep/resume and Windows logon still pending |
| AUD-009 / LOW | API examples retained HTTP8080 after default moved | docs/API.md | align current examples to10000 and distinguish browser HTTP from USB/LAN TLS | VERIFIED: current API examples checked against application.properties/production template | existing private runtime JSON/mappings are not silently migrated |
| AUD-011 / LOW | production form embedded unconditional HTTP development defaults | connectionDefaults.ts; ConnectionSettings.tsx | production defaults use USB HTTPS8444; HTTP10000 only with actual development-build flag | VERIFIED: default tests, release native cleartext rejection tests and production-asset scan finds no HTTP10000 development default | real trusted provisioning still requires an explicitly approved fingerprint and endpoint |

## Additional issue discovered by real runtime regression

The first post-fix real HTTP revoke test exposed a terminal SSE dispatch that Spring Security rejected after the response had committed. The socket closed with `ResponseEnded`, and Tomcat logged an authorization exception. This was not counted as a passing clean shutdown.

The fix permits only container **ASYNC completion of GET /api/v1/system/events carrying a server-only attribute set after authenticated, revocation-fenced registration**. It does not permit new REQUESTs, arbitrary async requests, other endpoints or client-supplied headers. Negative dispatcher tests and explicit MockMvc async completion were added. The repeated real HTTP test then completed cleanly, rejected the revoked token and left backend health UP. See the [Spring request-dispatch authorization model](https://docs.spring.io/spring-security/reference/6.5/servlet/authorization/authorize-http-requests.html). This closes the AUD-005 lifecycle path without weakening initial authentication.

## Automated execution results

| Actual command/check | Result |
| --- | --- |
| isolated scripts/build.ps1, including npm ci/lint/test/E2E, Maven clean verify, dotnet test/publish and Android build | PASS; completed without ReuseVerifiedBuild |
| final Maven clean verify after the terminal-dispatch and slow-cleanup corrections | **45 tests PASS**, failures/errors/skips0; production JAR rebuilt |
| Agent xUnit Release | **20 PASS**,0 failed/skipped; native providers mocked in relevant HTTP tests |
| tray runtime-state xUnit | **5 PASS**,0 failed/skipped; actual process identity readback included |
| frontend Vitest | **32 PASS**, including DOM timers, shared wire contract, browser/native forwarding, TLS defaults and real CLI template extraction |
| Playwright --workers=1 | **18 PASS**, Edge touch640x360,800x360,360x640 |
| TypeScript strict, ESLint, production Vite assets | PASS |
| Gradle testDebugUnitTest and :app:testReleaseUnitTest | **8 PASS per application variant**:7 native policy tests plus retained arithmetic template test |
| assembleDebug, :app:assembleDebugAndroidTest, assembleRelease | PASS; debug, test APK and unsigned release built |
| scripts/tests/lifecycle.tests.ps1 | PASS; command mocks only, no actual startup registration |
| Agent and tray Release publish / Windows ZIP / Inno compilation | PASS; artifacts remain RC/unsigned, not published |
| npm audit --json | PASS, exit0, zero reported vulnerabilities after all dependency changes |
| NuGet vulnerable-package queries for solution and tray | PASS, exit0, no reported vulnerable packages; not a universal security clearance |
| real isolated production HTTP/TLS/SSE smoke | PASS: health, authenticated Agent, anonymous denial, flat SSE, stream revoke/401, provisioned TLS acceptance, untrusted TLS rejection, loopback-only listeners |

Historical audit reproductions remain intact. Sensor and macro assertions were promoted into maintained tests; SSE regression now uses the real corrected producer contract and rejects the historical nested payload. Assertions were not weakened to accept broken wire data. No test was removed merely to obtain a green build.

Initial regression runs found fixture resource/numeric-node test setup issues and a timer-effect lint error; these were corrected and rerun. The initial unqualified Android instrumentation-assembly task also attempted third-party Cordova sample test APKs with incompatible legacy Kotlin stdlib. The build now targets **:app:assembleDebugAndroidTest**, the DEVDECK instrumentation APK, while retaining normal unit/debug/release tasks. No third-party assertion was edited or dependency-security check disabled to hide this.

## Physical Android verification

The operator explicitly selected the USB-connected Xiaomi2109119DG (Android14/API34) and approved instrumentation. Installation used adb -s with that uniquely identified authorized physical target, -r to retain application data, and -t for the test APK. No uninstall, pairing reset, data wipe or reverse-map change was performed. Existing pairing contents were not inspected or used by tests.

The first test-APK install was blocked by Android INSTALL_FAILED_USER_RESTRICTED. After the operator unlocked/approved it, installation and3 tests passed. The final built APK was installed again and the same3 tests passed against it:

- target context application ID is com.devdeck.app;
- Android Keystore encrypted round-trip, a fresh nonce, reload and removal of only the generated test alias;
- tampered ciphertext fails closed.

Credential tests used unique devdeck_test_* preferences/aliases and cleaned only those test objects. Cold launch of the final APK returned Status:ok, COLD, TotalTime1629ms in one observation; the process remained present. The landscape Home UI was visually inspected on the phone: bundled dashboard rendered, Offline was shown, and CPU/RAM/GPU/battery readings were unavailable rather than fabricated. This single observation is not a percentile or frame-rate benchmark. Portrait/all-pages/native lifecycle/real paired transport are not certified by it.

## Performance and resource scope

A before/after release-mode smoke measurement used separate private profiles and loopback ports19091–19094/19191–19194. LAN was disabled, no ADB device selected, default conservative GPU policy retained, no tray/browser workload and no hardware commands executed. Each build used one5second sample per forced STANDBY/ECO/ACTIVE mode after6second mode settling and8second startup warm-up. Backend/Agent CPU is normalized to all logical processors. Both isolated stacks were stopped through their owned supervisor.

| Mode | Before CPU total % | After CPU total % | Before total working set MiB | After total working set MiB | Before private committed MiB | After private committed MiB |
| --- | --- | --- | --- | --- | --- | --- |
| STANDBY |0.08|0.11|299.5|288.7|329.9|301.7|
| ECO |0.54|0.59|336.2|317.4|355.8|334.9|
| ACTIVE |0.62|0.65|336.1|327.3|354.7|344.1|

This small sample does **not** demonstrate an optimization or regression: startup, cache/GC and ordinary system noise dominate these differences. It excludes tray/supervisor CPU and Android rendering. Working set is not private working set; private committed bytes are a different measure. Sampler/resource policy was not tuned. The final terminal-SSE authorization correction is outside this no-SSE sampling workload. Actual CPU/memory budgets for all components, soak/leak behavior, USB/Wi-Fi percentiles/failover and dGPU residency remain unverified. No severe leak or power defect was confirmed, and no speculative JVM/GPU tuning was introduced.

## Runtime, security and remaining blockers

The real runtime smoke used only the isolated release profile: known local certificate provisioning via curl --cacert, normal hostname checking, an ephemeral test pairing and device-scoped revocation. Untrusted TLS failed validation; no --insecure/SkipCertificateCheck or host trust-store change was used. Three owned listeners were loopback-only; no LAN/firewall/ADB exposure was enabled. The test credential belonged to the disposable profile, not to the phone. Owned processes were shut down afterward.

No confirmed Critical or High software finding remains open after these regressions. Broader release approval still requires:

1. Actual authenticated phone USB/Wi-Fi pairing, cable loss/restoration, no-cellular fallback, sleep/resume and ambiguity tests.
2. Real sensor/reference-tool comparison and approved audio/display/media/G-Helper writes on the target laptop/monitors/hubs.
3. Disposable Windows logon, tray crash/recovery, clean installation/upgrade/uninstall and explicit startup-task migration. No clean VM/logon session was used here.
4. Long soak/full-process performance, reliable dGPU residency and old Android/API24 validation.
5. Complete Java/Android advisory coverage and redistribution/license review. The Phase9 Java scan lacked its local vulnerability database; unchanged Java runtime dependencies do not turn that blocked scan into PASS.
6. The owner's legitimate Android release signing identity and an explicit Windows distribution trust/signing policy. Release APK and installer remain unsigned; only debug APK was installed.

Broader secure discovery, pairing UX and automatic USB enrollment improvements are deferred to Phase9.2. Existing normal runtime USB restoration uses the Agent's persisted operator selection and does not prompt with Read-Host; the one-time interactive connect-usb script remains an explicit setup path. No automatic device selection or wireless ADB was added.

## Artifacts and evidence

Build outputs are isolated under `P:/DevDeck/.tools/phase91-release/dist/`, retaining the existing1.8.5-rc label; they are not a new published release. The older dist artifacts and all Phase9 evidence were preserved. Final hashes, component-JAR consistency and manifest verification are recorded in `audit/phase91/evidence/artifacts.json`; test/scan/runtime/benchmark summaries and sanitized logs are kept beside it. See [release gates](RELEASE_READINESS.md), [test matrix](TEST_MATRIX.md) and [remediation plan](REMEDIATION_PLAN.md).

The final backend was rebuilt and retested after the real-SSE completion defect; unchanged frontend/Agent/tray/Android regressions are not falsely described as rerun after a backend-only change. Packaging is refreshed using those verified outputs. Source/test/configuration changes are listed in `audit/phase91/evidence/changed-files.json`. No percentage code coverage or full production hardware approval is claimed.
