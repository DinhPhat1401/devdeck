# Phase 10.1 verification mapping

Audited revision637ddeb, NOT READY; no product remediation. All paths below refer to the current audit; original traceability is preserved beneath this section.

| Requested checkpoint | Evidence | Outcome / gap |
| --- | --- | --- |
| A Previous finding verification | FINAL_REAUDIT.md; previous-findings.json | Ten VERIFIED_FIXED in scoped software checks, AUD-006 NOT_PHYSICALLY_VERIFIED |
| B Clean production builds | FINAL_ACCEPTANCE_REPORT.md; audit/phase101/README.md; source-manifest/artifacts/signing JSON | Builds and baseline suites PASS; unsigned outputs, clean OS not available |
| C Independent security | FINAL_SECURITY_VALIDATION.md; extra Java5, live two-client TLS, native6, advisory evidence | Tested boundaries pass; RA-101-003/runtime advisory triage blocks release |
| D Connections CON-01–24 | TEST_MATRIX.md; PHYSICAL_TEST_GUIDE_VI.md batch3 | Selected USB/native/restarts verified narrowly; actual Wi-Fi/failover/DHCP/cables/hubs open |
| E Hardware/macros | hardware-controls/display-technology/monitoring-reference JSON; supplemental xUnit; existing macro tests | Volume/mute restore PASS, display FAIL RA-101-004; other real controls/macros not run |
| F Performance/soak | BENCHMARK.md; performance-summary/soak JSON | Short three-process windows and184sec soak; no Tray/physical-route RTT/long stability/dGPU proof |
| G Independent install | Identity/DACL/migration/uninstall mocks; native-gui.json | CleanVM/secondPC not available; no GUI/logon or actual upgrade/uninstall acceptance |
| H Android release | apk-review/signing/phone-source-equivalence JSON | Native code tested; new web bytes not installed; unsigned release not directly installable |
| I Source/artifact safety | package-review/history-review/advisories JSON, existing notices/SBOM | Limited scan; historical private-path example, unresolved signing/license/native obligations |
| Physical assistance | PHYSICAL_TEST_GUIDE_VI.md | Nine batches, actual-result/evidence/restore fields; unexecuted cases remain blank |
| Release gates/report | RELEASE_GATE_REPORT.md; FINAL_ACCEPTANCE_REPORT.md; REMEDIATION_PLAN.md | NOT READY; four targeted findings; no Phase11/publish |

---

# Phase 10 requirement mapping

| Checkpoint | Implementation/evidence | Limit |
| --- | --- | --- |
| A hardware independence | WindowsHardwareIdentity, HardwareCapabilityRegistry, CapabilityRegistryService; provider/JUnit tests | No physical multi-vendor certification |
| B independent config | per-user setup/DPAPI, sanitized templates, schema-v2 backup/migration | No portable credential copy between machines |
| C first run | FirstRunWindow via existing tray/supervisor/OwnerClient | Native GUI/disposable-VM walkthrough pending |
| D Android | unpaired redirect, QR/discovery/manual hints, paused profile and explicit replacement, Host-scoped native clients, WebView baseline | One active Host, old Android/tablets untested |
| E portable apps/macros | narrow Windows App Paths discovery, native local approval, bounded atomic revision writes, generic templates, existing macro allowlists | No remote executable registration; missing apps unavailable |
| F installer | win-x64/Windows11 gates, runtime manifest, optional shortcuts/startup, preserved per-user data and explicit deletion | External prerequisites not auto-provisioned; full install/upgrade/uninstall pending |
| G APK | stable com.devdeck.app, code11/name1.10.0-rc, bundled notices/assets, debug/unsigned variants | Legitimate production signing not supplied |
| H public source | reachable-history pattern review, current privacy redaction, ignores/examples, clean-source package | Historical personal directory remains in commit; no rewrite/secret-absence proof |
| I licenses | resolved inventory/CycloneDX, package texts, pinned upstream notices | Mono.Posix/native-source/legal clearance and owner project license pending |
| J docs | README/CHANGELOG/contribution/security/install/user/compatibility/pairing/troubleshooting/release/dev/Vietnamese quickstart | Historical reports kept historical |
| K compatibility | builds/tests plus isolated authorized-device checks | No second physical PC/network/old Android claim |

Final counts/artifacts: PHASE10_REPORT.md and ../audit/phase10/evidence/results.json. NOT READY for public release; Phase10.1 follows.

---

## Phase 9.2 implementation mapping

| Requirement | Implementation | Evidence / limit |
| --- | --- | --- |
| Independent installation identity | setup.ps1, ServerIdentityStore, private per-user data | identity.tests.ps1; independent UUID/key, same-key renewal and DACL checks |
| QR trust before secrets and explicit approval | PairingService, OwnerDevicesController, OwnerAuthorization, PairingPayload, PairedServerTrustManager | Backend/controller and physical native protocol checks; camera/human UI pending |
| Expiry, rotation, permission and revoke | DeviceCredentialStore, DeviceSecurity, PermissionProfile, TelemetryEvents, MacroEngine | 52 backend tests and real TLS/SSE/revoke smoke |
| Discovery and DHCP-safe identity | LanLifecycle/JmDNS, WindowsNetworkPolicy, HostDiscovery, controlled Wi-Fi DNS | Compiled/tested validators; physical LAN matrix open |
| Single USB owner and automatic restoration | AdbTunnelManager/IAdbCommands, delegated scripts and tray | 38 Agent tests; real selected-phone Agent restart restore |
| Connection/lifecycle preservation | Existing React manager and Kotlin native transport, queued-command generation/age gates | 34 frontend tests, 21 browser cases; live Wi-Fi switching pending |
| Ordinary Windows startup | Existing supervisor and native tray; explicit Interactive/Limited task actions | Lifecycle contracts and packaged start/restart/stop pass; real logon pending |
| Release gate | RELEASE_READINESS.md, THREAT_MODEL.md, PHASE92_REPORT.md | Independent re-audit and unresolved physical/signing gates remain required |

## Phase 9.2 validation update

The current connection security contract is [PAIRING.md](PAIRING.md). Automated evidence and unverified physical scenarios are recorded in [PHASE92_REPORT.md](PHASE92_REPORT.md). Previous phase results remain historical and do not verify the new protocol. Independent re-audit is required.

# Phase 0–8.5 requirements traceability — Phase 9 evidence

Baseline: [inventory](AUDIT_INVENTORY.md). PASS here means the cited automated check, not the entire feature on hardware. Physical scenario IDs refer to [TEST_MATRIX](TEST_MATRIX.md). No previous phase completion statement substitutes for this evidence.

| Requirement ID / phase | Requirement | Implementation | API or interface | Automated evidence | Physical IDs | Current status / limits |
| --- | --- | --- | --- | --- | --- | --- |
| R00 / 0 | monorepo, Java21/React/.NET10, localhost health, configs/scripts/docs | backend/pom.xml; frontend/package.json; windows-agent/DevDeck.slnx; scripts | /api/v1/health; /internal/health | Maven35, xUnit15, web build | INS-01/02/03 | build PASS; current API docs retain8080 (AUD-009) |
| R01 / 0–1 | envelope, validation, centralized errors, auth | backend/.../api; DeviceCredentialStore | /api/v1/* | DeviceApiTests, HealthTests, ConnectionSecurityTests | CON-16/17 | tested request rejection PASS; full security coverage incomplete |
| R02 / 1 | real hostname/OS/cores/CPU/RAM/disk/battery/network/uptime; shared interval sampler | system/OshiProvider, TelemetryService, Telemetry | /system/info, metrics, capabilities | TelemetryTests interval/reset/first-sample cases; DeviceApiTests | HW-01/02/08/18 | implemented; formula tests PASS; physical accuracy NOT PHYSICALLY VERIFIED; disk activity is not the same as capacity and has no separate public metric |
| R03 / 1 | local app ID registry, approved executable/URL/arguments, atomic writes | apps/AppRegistry, AppService, RegisteredApp | /apps; /apps/{id}/launch | RegistryTests; DeviceApiTests unknown/invalid/replay | MAC-01 | rejection logic PASS; real window launch NOT RUN |
| R04 / 2 | landscape/portrait touchscreen pages and typed states | frontend/src/features, components, api.ts | React routes; existing APIs | Playwright18 across640x360/800x360/360x640; Vitest21 | AND-05/06/14 | browser layout PASS; native old-device responsiveness unverified |
| R05 / 3 | playback/default device, volume, mute and WMI safe brightness | Agent audio/display providers; control/WindowsAgentClient; Hardware.tsx | /audio; /audio/volume; /audio/mute; /displays; /displays/{id}/brightness | Agent ControlTests with providers; backend DeviceApiTests | HW-09/13/16 | abstractions build/test PASS; native writes NOT PHYSICALLY VERIFIED; AUD-003 |
| R06 / 4 | LHM multi-GPU sensors, nullable units/availability/timestamps | Agent HardwareTelemetry; Telemetry hardware DTOs | /system/metrics; internal/hardware/sensors | HardwareTelemetryTests mocked provider; audit SensorContractTests FAIL2 | HW-03/04/05/06/07/18 | BROKEN pinned VRAM mapping/units (AUD-002); other sensor accuracy unverified |
| R07 / 4 | one shared SSE, reconnect, stale state, bounded chart history | TelemetryEvents; api.streamTelemetry; queries; monitor/readings | /system/events; telemetry/stale events | SSE count/history tests PASS; audit contracts FAIL2 | CON-04/05/10; PERF-04/10 | BROKEN real wire contract AUD-001; no live server-to-native contract test |
| R08 / 5 | ASUS G-Helper approved hotkeys/capabilities, sent vs verified | Agent performance provider and native hotkey integration | /performance; /performance/profile | ControlTests provider mocks | HW-17 | implemented; installed-version/profile verification on K6502VU NOT PHYSICALLY VERIFIED |
| R09 / 5 | DDC/CI, per-app audio, mic and media capabilities | Agent external display/advanced audio/media providers | /audio/sessions; /microphone; /media/*; /controls/capabilities | Agent HTTP/provider tests | HW-10/11/12/14/15/16 | implemented; external monitor/hub/audio validation outstanding |
| R10 / 5.5 | bundled Capacitor Android app, minimal permissions, secure credentials | capacitor.config.ts; Android manifest; DevDeckConnectionPlugin | native bridge; /pairing/exchange | APK debug/release compile; metadata inspection; Android template1 | AND-01/02/03/04/13 | build PASS; release unsigned; meaningful native tests absent; AUD-010 |
| R11 / 5.5 | stable paired identity, short-lived/single-use/rate-limited invitations, revocation | PairingService, DeviceCredentialStore, LocalOperationsController | /pairing/exchange, devices/{id}/revoke; /local/pair | ConnectionSecurityTests5 plus API tests | AND-04; CON-16/17 | new-request revoke PASS; stream revoke gap AUD-005; live trusted provisioning unverified |
| R12 / 5.5 | explicit selected physical USB reverse, no wireless device selection | Agent Adb integration; scripts/adb-common/connect/check/disconnect | /connection/status/capabilities; internal/adb/status | Agent parser/filter tests | CON-01/03/06/07/08/09 | source/logic inspected; one authorized ADB handset inventoried; complete USB trust not verified now |
| R13 / 5.5 | Wi-Fi TLS on approved private endpoint/network only | Spring TLS connector; Kotlin network/pinning | /connection/status; HTTPS8443 opt-in | Java identity/route unit tests; source review | CON-02/14/15/16 | implemented; real LAN/tls/fallback NOT PHYSICALLY VERIFIED |
| R14 / 5.5 | AUTO_USB_FIRST / USB_ONLY / WIFI_ONLY, hysteresis/backoff, single manager/stream | connectivity/transport and transportLogic; Kotlin subscription ownership | connection native bridge/events | transport.test.ts; browser connection E2E | CON-03/04/05/10/11/12/13/18; PERF-11 | decision tests PASS; physical timing/lifecycle not verified; pending slider AUD-003 |
| R15 / 5.5–6 | scoped idempotency/status and no blind replay | backend command store; api.ts; macro ledger | /commands/{id}; POST command Idempotency-Key | API replay/ambiguity tests; MacroEngineTests | MAC-06/07/08/11 | bounded in-memory command ledger; no exactly-once across restart; macro ambiguity AUD-004 |
| R16 / 6 | validated sequential macros, cancellation/timeouts, progress/restart | macro/MacroModel, MacroEngine, MacroActions, MacroFiles | /macros; /macros/{id}/execute; /executions | MacroEngineTests6 PASS; audit ambiguity FAIL1 | MAC-02/03/04/05/06/07/08/11 | sequencing tests PASS; connection-loss classification BROKEN |
| R17 / 6 | smart workspaces and managed processes, approved definitions, PID ownership/health allowlists | macro/ManagedProcesses; workspace catalog | /workspaces; /processes/{id}/start or stop | MacroEngineTests unsafe health/unknown ownership rejection | MAC-09/10/11/12 | implemented; live PID reuse/graceful process trees not verified |
| R18 / 7 | widgets/profiles/import/export/revisioned atomic layouts and scoped offline cache | frontend dashboard model/widgets/store; backend dashboard repository | /dashboard/layout | DashboardRepositoryTests; model.test; browser custom dashboard | AND-10/11/12 | validation/conflict tests PASS; physical Android cache/profile/orientation pending |
| R19 / 7 | foreground-only keep-awake/brightness, fullscreen/haptics/back | DevDeckWindowPlugin; MainActivity; React Android lifecycle | native window bridge | build/source inspection; no dedicated native tests | AND-07/08/09/12/13 | implemented; behavior NOT PHYSICALLY VERIFIED |
| R20 / 8 | Windows production ZIP, backend-served React, Android bundled assets, no Node runtime | build.ps1; DashboardPages; setup/start; build-android | loopback browser; USB HTTPS; optional LAN TLS | full production pipeline PASS; ZIP108 hashes match; installer compiled | INS-01/02/03/05/08 | runtime requirements documented; clean install/upgrade NOT RUN; provenance dirty tree; release unsigned |
| R21 / 8 | owned startup/shutdown/restart, interactive optional logon, bounded retries | scripts/start/stop/restart/status/autostart; production-common | PowerShell Task Scheduler/local operator API | source review; no new lifecycle mutation tests | WIN-01/02/04/05/06/07/08/09/10 | implementation present; logon tray gap AUD-006; hardware lifecycle not verified |
| R22 / 8 | secure diagnostics, sanitized export and harmless latency benchmarking | diagnostics controllers/scripts; benchmark-host; frontend RuntimeDiagnostics | local diagnostics, connection/status | compilation/source review | PERF-09/10/11/12 | tools present; production export/benchmark NOT RUN; no fabricated benchmark |
| R23 / 8.5 | native tray with host/route/resource status and lifecycle actions | windows-agent/src/DevDeck.Tray/Program.cs | scripts/local controls | Release build PASS; no tray UI tests | WIN-03/04/05/06/07 | implemented but stale-file defect AUD-007 and logon omission AUD-006 |
| R24 / 8.5 | ACTIVE/ECO/STANDBY/PAUSED, authenticated demand/expiry and separate transport state | ResourceModeManager, TelemetryService; Agent HardwareDemand | /local/monitor; internal/hardware/sampling | ResourceModeTests2; HardwareDemandTests; TelemetryTests | PERF-01/02/03/04/05/06/08/10 | state/lease unit behavior PASS; actual resource budgets/sleep not measured |
| R25 / 8.5 | conservative GPU power behavior and bounded resource use | Agent HardwareTelemetry policy; Kotlin/React stream ownership | sampling policy; telemetry demand | provider disposal/lease mocks and source review | PERF-07/08/09/11/12 | no verified dGPU residency or long soak; no power-plan mutation |
| R26 / 8.5 | installer, upgrade/preservation/uninstall and runtimes | installer/DEVDECK.iss; production scripts; WINDOWS_INSTALLER | per-user setup.exe | Inno compilation/signature inspection only | INS-01 through INS-10 | build PASS; full clean-install/upgrade/uninstall matrix NOT RUN; redistribution clearance incomplete |

## Coverage gaps and unmatched claims

- Native Android coverage is mostly compilation: the local test checks arithmetic, and the instrumentation scaffold has an obsolete expected package (AUD-010). There is no basis for treating it as native TLS/Keystore/lifecycle verification.
- E2E mocks flatten the SSE object, so they verify a different contract than Spring actually emits. An implementation plus passing mock tests is insufficient (AUD-001).
- API documentation is handwritten; the backend POM does not currently integrate Springdoc/OpenAPI generation despite its appearance in the preferred stack. No generated OpenAPI verification is claimed. Release pairing inputs still default to a development HTTP address even though native release validation rejects it (AUD-011); bundled local assets must not be confused with correct production endpoint defaults.
- Physical sensor/transport/logon/installer claims in older documentation must retain their historical qualifiers. Current phase verification is shown above and in the matrix.
- No test was found that would justify claiming exactly-once side effects across backend restart, dGPU sleep from zero load, real profile switching from sent hotkeys, or full old-Android compatibility from minSdk24.
- Template Android arithmetic/package tests have no substantive native product requirement coverage. They must not inflate feature verification.

## Phase 9.1 traceability delta — 2026-12-03

| Original requirement IDs | Remediation / new evidence | Current scope |
| --- | --- | --- |
| R01,R07,R11 | AUD-001/005: Java/TS contract fixture, real authenticated SSE, revocation race/async completion/default-deny tests, real release HTTP/TLS smoke | Software VERIFIED; real phone transport/fallback pending |
| R05,R14,R15,R16 | AUD-003/004: real DOM debounce scope cancellation, current-connection guard, typed unknown outcomes, lost-response HTTP mock and no replay/continuation | Software VERIFIED; disruptive hardware failure injection not run |
| R06 | AUD-002: pinned LHM0.9.6 Data/SmallData used-memory taxonomy/units;5 adapter regressions | Adapter VERIFIED; native GPU readings/residency unverified |
| R10,R19 | AUD-010/011: native policy tests in both variants,3 physical Keystore/ID tests, cold offline Home launch; HTTPS-only release defaults/asset scan | Defined tests VERIFIED; native routing/window lifecycle/old Android pending |
| R20,R26 | AUD-008: patched pinned CLI dependency, actual extraction/cap sync, full production build/installer compile | Build VERIFIED; signing/clean install/upgrade/license gates pending |
| R21,R23 | AUD-006/007: tray bootstrap delegates existing supervisor; PID/session/start/path+freshness checks; mock task and5 tray tests | Software fixed/tested; actual logon/task install NOT_PHYSICALLY_VERIFIED |
| R24,R25 | Resource state/lease suites retained; isolated before/after sample and owned shutdown | No new severe resource defect confirmed; budgets/soak/dGPU still pending |
| R00 | AUD-009 current API10000 examples; USB TLS8444 and optional LAN8443 remain separate | Documentation VERIFIED; no silent migration of private profiles |

Original Phase9 status rows are retained as historical evidence, not current open-defect claims. See [detailed finding scope and test commands](REMEDIATION_REPORT.md).
