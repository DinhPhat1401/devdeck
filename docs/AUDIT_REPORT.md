# Phase 9 independent audit

> Historical Phase9 findings are preserved below. Subsequent Phase9.1 remediation is recorded in [REMEDIATION_REPORT.md](REMEDIATION_REPORT.md); original severities and reproductions are not current unresolved-defect counts.

Audit date: 2026-12-03 (Asia/Saigon). Final status: **NOT READY**.

## Scope and evidence

The audited baseline is commit `7880e26b785acdcdcb387d1536fb38946bcf7332` **plus the existing dirty working tree**, not that commit alone. Phase 8.5 and port-alignment changes were already present. No product source was changed during this audit. Builds ran in `P:/DevDeck/.tools/phase9-audit`; isolated reproductions and retained evidence are in `audit/phase9/`. Prior completion claims were not treated as current verification. See [inventory](AUDIT_INVENTORY.md), [test matrix](TEST_MATRIX.md), [security](SECURITY_AUDIT.md), [performance](PERFORMANCE_AUDIT.md) and [release gates](RELEASE_READINESS.md).

The existing build pipeline passes 35 backend tests, 15 Agent tests, 21 frontend unit tests, 18 browser E2E tests and one Android template unit test. Additional audit reproductions fail five assertions across three independently reproduced defects. No installation, uninstallation, startup registration, hardware write or disruptive macro was executed. ADB inventory detects one authorized handset; this is not proof of a working authenticated USB route.

## Architecture assessment

The existing stack and component boundaries remain appropriate. Spring controllers delegate to services/providers/clients; native APIs remain in the Agent. JSON repositories use atomic replacement, managed-process definitions stay local, and Android routes reuse a central connection manager. Monitoring uses cached snapshots, bounded SSE senders, leases and bounded frontend history. A complete rewrite is not justified.

The most consequential boundary defect is the unchecked SSE wire contract (AUD-001). TypeScript assertions hide a different Java record shape, and browser mocks repeat the frontend assumption. Native Kotlin forwards the same incompatible object. Reusable widgets have stronger generation checks than the legacy Hardware panel; those paths need equivalent safety (AUD-003). Hardware adapter tests mostly mock the provider and do not test the pinned library's sensor taxonomy (AUD-002). Lifecycle and failure classifications need focused changes, not a stack migration.

## Findings register

Paths below are relative to `P:/DevDeck`. Line references describe the audited working tree. Confirmed means source evidence or deterministic isolated reproduction; it does not imply physical hardware reproduction.

### AUD-001 — HIGH — SSE payload does not match either client

- Category/component: functional correctness; Spring telemetry, browser and Android UI. Release blocking: **yes**. Confidence: high; reproduced.
- Files/symbols: `backend/src/main/java/dev/devdeck/system/TelemetryEvents.java:82`, `send`; `Telemetry.java:39`, `Snapshot`; `frontend/src/api.ts:125` and `:186`, `streamTelemetry`; `frontend/src/features/queries.ts`, `useMetrics`; `frontend/tests/dashboard.spec.ts:104`.
- Evidence: Spring serializes `{info, metrics}`. Both frontend paths cast that object directly to `Metrics`, whose `sampledAt`, `cpuPercent`, etc. must be top-level. `history` discards it because the timestamp is undefined. The query cache can replace a valid initial REST result with the wrong shape; subsequent readings become unavailable and live history does not advance. This contradicts the documented REST/SSE equivalence.
- Reproduction: copy `audit/phase9/contracts.test.ts` into isolated `frontend/src/phase9-audit.test.ts`; run `vitest run src/phase9-audit.test.ts`. Both tests fail: expected timestamp becomes undefined, and expected one chart sample becomes zero. The actual production parser is used with an in-memory SSE response, without a live server.
- Remediation: choose one versioned SSE schema, serialize/unwrap it consistently in browser and native paths, validate it at runtime, and update API docs. Regression: serialize the real Java DTO into a fixture consumed by both clients; exercise an actual authenticated streaming response and initial REST-to-SSE transition. Do not just change the mock to another assumed shape.

### AUD-002 — MEDIUM — Pinned LibreHardwareMonitor sensor mapping is incompatible

- Category/component: hardware accuracy; Windows Agent. Release blocking: **yes for the advertised GPU-memory feature**. Confidence: high; reproduced without hardware.
- Files/symbols: `windows-agent/src/DevDeck.Agent/HardwareTelemetry.cs:262`, `HardwareFeature.Category`; `:278`, `Unit`; `:168`, raw value forwarding. Dependency: `DevDeck.Agent.csproj`, LibreHardwareMonitorLib **0.9.6**.
- Evidence: only `SensorType.Data` is accepted as GPU memory, whereas the pinned NVIDIA implementation creates `SmallData` for GPU Memory Used/Total/Free and D3D memory. These sensors are skipped. `Data` is labeled `B` without conversion, although 0.9.6 defines it as 2^30 bytes and `SmallData` as 2^20 bytes. Latest upstream behavior must not be substituted for the pinned release.
- Primary evidence: [0.9.6 sensor units](https://github.com/LibreHardwareMonitor/LibreHardwareMonitor/blob/v0.9.6/LibreHardwareMonitorLib/Hardware/ISensor.cs), [0.9.6 NVIDIA sensors](https://github.com/LibreHardwareMonitor/LibreHardwareMonitor/blob/v0.9.6/LibreHardwareMonitorLib/Hardware/Gpu/NvidiaGpu.cs).
- Reproduction: copy `audit/phase9/SensorContractTests.cs` to the isolated Agent test project and filter `Phase9SensorContractTests`. Two failures: `SmallData` category is null; `Data` unit is B instead of GiB. No GPU polling is performed.
- Remediation: support both types and convert to a canonical unit or emit accurate units; distinguish used/total/free rather than grouping all memory values indiscriminately. Regression: exact 0.9.6 taxonomy and conversions, multiple GPUs, missing sensors. Physical: compare supported VRAM readings against an independent tool with explicit GPU polling consent.

### AUD-003 — MEDIUM — Pending legacy slider writes survive transport changes

- Category/component: command safety; React Hardware panel. Release blocking: **yes for transport command safety**. Confidence: high from source; native timing scenario not physically reproduced.
- Files/symbols: `frontend/src/features/Hardware.tsx:19` and `:26`, `Slider`; `:41`, `Hardware` mutation; `:56` and `:76`, keys; `frontend/src/api.ts:69`, request route selection.
- Evidence: the 350ms timer is cleared only on unmount or a newer input. Changing `busy` disables the input but does not cancel the existing timer. Slider keys use device/display ID rather than connection generation. The mutation does not capture/verify generation or recheck `canControl`. If switching finishes before the timer fires, the old value uses the newly active native route. The generation-safe custom widget does not protect this older panel.
- Reproduction plan: in an isolated native bridge mock, move a slider, change generation/route within 350ms, complete reconnect, then advance fake timers. Assert zero writes from the former generation. This timing test was not added during the audit; static control-flow evidence is confirmed.
- Remediation: cancel/reset drafts on disable, generation/session/device changes; validate the originating generation immediately before dispatch. Regression: switch, background, unpair and default audio device changes during debounce. Do not resubmit the queued value after reconnect.

### AUD-004 — MEDIUM — Macro connection errors are classified as definite failure

- Category/component: automation outcome safety; Spring MacroEngine. Release blocking: **yes for reliable ambiguous outcomes**. Confidence: high; reproduced with a mock action.
- Files/symbols: `backend/src/main/java/dev/devdeck/macro/MacroEngine.java:202`, `ExecutionException` handler; `backend/src/main/java/dev/devdeck/control/WindowsAgentClient.java`, `call`, RestClientException mapping.
- Evidence: an Agent response lost after dispatch becomes HTTP 503. The engine classifies every `ExecutionException` as FAILED and may continue when `continueOnError` is enabled. Only the engine's own timeout uses UNKNOWN. A 503 does not prove the side effect did not happen. No automatic duplicate execution was demonstrated; the defect is false certainty and potentially unsafe continuation/manual retry decisions.
- Reproduction: isolated `MacroAmbiguityTests` injects the client's 503 failure mapping after simulated dispatch. Expected UNKNOWN, actual FAILED. No hardware is called.
- Remediation: propagate typed pre-dispatch rejection versus possibly-dispatched outcome; retain UNKNOWN and stop dependent steps when uncertain. Regression: before-connect rejection, reset after execution, timeout, cancellation, continue-on-error and restart ledger handling for non-idempotent actions.

### AUD-005 — MEDIUM — Revocation does not disconnect an existing telemetry stream

- Category/component: confidentiality/revocation; Spring device security and SSE. Release blocking: **yes unless a bounded revocation grace is explicitly accepted**. Confidence: high source evidence; live revoked-stream timing not measured.
- Files/symbols: `backend/src/main/java/dev/devdeck/api/DeviceSecurity.java`, request authentication; `backend/src/main/java/dev/devdeck/connection/DeviceCredentialStore.java:61`, `revoke`; `backend/src/main/java/dev/devdeck/system/TelemetryEvents.java:44`, emitter lifetime and `Client`.
- Evidence: revocation removes the credential for future requests. SSE clients retain neither the device ID nor a revocation callback/recheck. An already authenticated stream can continue publishing until its 120-second emitter timeout or disconnect. Reconnect must authenticate again. This is a telemetry disclosure window, not evidence that revoked devices can send new control requests.
- Reproduction plan: open authenticated SSE, revoke through the authorized operator flow, publish a snapshot and verify stream termination; existing tests only verify new authentication rejection. Do not revoke the user's real handset during audit.
- Remediation: index streams by principal and disconnect on successful revocation; alternatively document/approve a strict grace policy. Regression: concurrent revoke/publish/connect and no client-count/lease leak.

### AUD-006 — MEDIUM — Logon autostart omits the native tray

- Category/component: Windows lifecycle usability. Release blocking: no by itself; **Windows integration gate remains incomplete**. Confidence: high source evidence; actual logon not tested.
- Files/symbols: `scripts/autostart.ps1:10`, Install action; `scripts/start.ps1`, Foreground supervisor; `installer/DEVDECK.iss:40`, optional autostart; `:41`, post-install tray launch.
- Evidence: the task starts only `start.ps1 -Foreground`. That script starts Agent/backend but never the tray. The installer opens a tray only for its post-install session. Consequently the next logon can run the host with no tray control surface despite the desktop integration expectation.
- Remediation: define one explicit interactive bootstrap owning tray/supervisor coordination, preserving current single-instance checks. Regression: task action inspection and isolated logon with autostart enabled/disabled, no duplicate supervisors, tray exit cleanup.

### AUD-007 — MEDIUM — Tray trusts stale runtime state after supervisor loss

- Category/component: lifecycle/status accuracy; Windows tray. Release blocking: no by itself. Confidence: high source evidence; crash scenario not executed on the user's stack.
- Files/symbols: `windows-agent/src/DevDeck.Tray/Program.cs:67`, `Refresh`; `:71`–`:81`, runtime-to-label mapping; `scripts/start.ps1:119`, runtime ownership records.
- Evidence: Refresh reads state/transport/mode from runtime.json and labels it Running/Connected without checking its recorded manager/child PID identity or freshness. An abruptly killed supervisor cannot run finally to remove the file. The tray may indefinitely show Running or Connected after the processes have exited. The lifecycle scripts' PID/start-time protection is not applied to tray status.
- Remediation: validate recorded process identity and bounded status freshness; display unavailable/degraded for stale state. Regression: stale file, PID reuse, supervisor crash, partial Agent failure and restart. Never terminate a process based solely on the stale file.

### AUD-008 — HIGH — Build dependency has active vulnerability advisories

- Category/component: dependency/supply-chain security; frontend build tooling. Release blocking: **yes for the security/release pipeline gate**. Confidence: high for affected package presence; exploitability in DEVDECK was not demonstrated.
- Files/symbols: `frontend/package-lock.json:4187`, `node_modules/tar`, version **7.5.24**, dev=true; `frontend/package.json`, Capacitor CLI toolchain.
- Evidence: `npm audit --json` exits 1 and reports one High affected package, zero Critical, and multiple advisories (one package is not multiple independent project findings). Example: [GHSA-mhqm-9wj8-w7r4 / CVE-2026-140244](https://github.com/advisories/GHSA-mhqm-9wj8-w7r4). Full response is retained in `audit/phase9/evidence/phase9-npm-audit.json`.
- Impact: malicious archive processing in affected build tools can violate extraction boundaries. This is a development/build dependency, not evidence of arbitrary remote execution through the shipped React bundle, and no malicious archive was executed.
- Remediation: establish the exact parent dependency path, choose compatible patched tooling/override after reviewing all advisory ranges, regenerate lockfile, and rebuild clean artifacts. Do not blindly accept npm audit fix --force. Regression: npm ci, lint, Vitest, Playwright, cap sync, both APK variants; repeat the scan and document any accepted residual risk.

### AUD-009 — LOW — API instructions retain the previous backend port

- Category/component: documentation/configuration. Release blocking: no. Confidence: high.
- Files/symbols: `docs/API.md:5`, `:6`, endpoint table, and example `$api` URL; current `config/production.example.json:4` and application properties use 10000.
- Evidence/reproduction: copy the documented 8080 URL under default current configuration; it targets the wrong listener. Optional USB/Wi-Fi TLS ports remain separately configurable and should not be globally replaced.
- Remediation: reconcile current defaults and distinguish development HTTP, USB HTTPS and LAN HTTPS; preserve historical benchmark ports as historical data. Regression: search current setup/API examples against configuration and exercise a new production configuration with custom ports.

### AUD-010 — MEDIUM — Android instrumentation scaffold asserts the wrong application ID

- Category/component: test correctness; Android verification. Release blocking: **mandatory native verification remains blocked**, rather than proof that the APK cannot start. Confidence: high source evidence; device test was not executed because connected tests install APKs, which this audit explicitly avoids.
- Files/symbols: `frontend/android/app/src/androidTest/java/com/getcapacitor/myapp/ExampleInstrumentedTest.java`, `useAppContext`; `frontend/android/app/build.gradle:10`, applicationId.
- Evidence: instrumentation expects `com.getcapacitor.app`, while the app actually packages `com.devdeck.app` (also independently confirmed by aapt). The only Android local unit test is the template `addition_isCorrect`; there are no meaningful automated native connection/Keystore/lifecycle tests in the existing suite. Passing that single unit test does not verify the Kotlin plugin.
- Remediation: correct the package assertion and add targeted native identity, TLS-pin, route cancellation, encrypted-store and stream/window lifecycle tests. Regression: run host-safe native unit tests and connected instrumentation only on an explicitly approved isolated device/test profile. Preserve the real handset's pairing data. Do not mark the current instrumentation test as passing.

### AUD-011 — LOW — Release pairing form defaults to a rejected development URL

- Category/component: production configuration/Android UX. Release blocking: no by itself; the operator can enter the approved HTTPS endpoint. Confidence: high; source and rebuilt asset confirmed, device pairing not executed.
- Files/symbols: `frontend/src/features/connectivity/ConnectionSettings.tsx:21` and `:22`, pairing/USB field initializers; `frontend/android/app/src/main/java/com/devdeck/app/connection/DevDeckConnectionPlugin.kt:374`, `validateBaseUrl`.
- Evidence: both fields unconditionally start at `http://127.0.0.1:10000`, and that string is present in rebuilt bundled `frontend/dist/assets/index-B3Qi7nxY.js`. Release native validation correctly rejects HTTP (debug loopback is the only exception), so submitting the default production form fails. This is a development default embedded in the production pairing UI, distinct from Capacitor's correctly local/bundled server configuration; no TLS bypass is demonstrated.
- Remediation: use explicit trusted provisioning input or release-appropriate HTTPS defaults, with development settings behind an explicit development configuration. Regression: release form/native validation contract and real trusted USB HTTPS pairing; retain rejection of HTTP in release.

## Counts and boundaries

Confirmed findings: **0 Critical, 2 High, 7 Medium, 2 Low, 0 Informational**. Eleven total. Five failing audit assertions reproduce AUD-001 (2), AUD-002 (2), AUD-004 (1); other findings are source-confirmed with runtime limits stated individually. Mandatory verification gaps are not inflated into additional defects.

No confirmed unauthenticated remote control, arbitrary remote command execution or trust-all TLS implementation was found in the reviewed paths. This is not a penetration-test certification or a complete dependency clearance. Java vulnerability checking is blocked by the absent local advisory database; Android transitive vulnerability scanning, native lifecycle tests, full history secret analysis and redistribution-license clearance remain incomplete.

## Release recommendation

**NOT READY** because confirmed release blockers exist, especially live telemetry contract and uncertain command outcomes. Successful compilation does not override them. Resolve [Phase 9.1 tasks](REMEDIATION_PLAN.md), rerun contracts and full suites, and complete the critical physical/installer matrix before changing the release status. No release was published and no fixes were automatically applied.

## Phase 9.1 subsequent remediation — 2026-12-03

All eleven original findings were reconfirmed. AUD-001/002/003/004/005/007/008/009/010/011 have software regression verification; AUD-006 is fixed and passes mocked task-action/build checks, while actual logon remains NOT_PHYSICALLY_VERIFIED. Original counts remain historical:0 Critical,2 High,7 Medium,2 Low. No finding was classified FALSE_POSITIVE. The real release HTTP smoke additionally exposed and resolved terminal SSE ASYNC authorization failure within AUD-005. Phase9.1 is PASSED WITH LIMITATIONS; no known Critical/High code defect remains open, but production hardware/distribution gates are not approved. See [remediation evidence](REMEDIATION_REPORT.md).
