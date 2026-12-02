# Phase 9 performance and reliability audit

> Historical Phase9 measurement limits remain below. Phase9.1 adds a bounded before/after smoke observation, documented separately at the end and in [REMEDIATION_REPORT.md](REMEDIATION_REPORT.md).

Date: 2026-12-03. Source/build evidence: [inventory](AUDIT_INVENTORY.md). This document distinguishes reviewed implementation, earlier measurements, current automated tests and missing performance measurements.

## Reviewed behavior

OSHI sampling is shared and cached; API readers do not independently resample hardware. CPU/network utilization uses interval deltas and permits unavailable first samples. A single Agent collector publishes hardware snapshots; resource leases downgrade expired demand and release the provider for STANDBY/PAUSED. The source separates connection status from resource mode. Battery policy can choose ECO rather than silently changing a Windows power plan. GPU polling is opt-in/conservative and no software reading is treated as proof of dGPU sleep.

Spring TelemetryEvents caps clients at64, uses four sending threads and a128-slot queue, and coalesces pending snapshots per client. Emitters expire after120seconds; request/connection timeouts bound some stale work. React history is bounded to61 samples, a60second window and up to64 sensors/sample. Kotlin scopes streams by subscription/generation and bounds cached HTTP clients. These are inspected bounds, not measured leak-free guarantees. Long native WMI/DDC/driver calls and post-sleep behavior require physical observation.

Resource-mode unit tests and Agent demand tests pass. The SSE payload defect AUD-001 prevents claiming that resource charts work end to end. AUD-002 prevents declaring pinned GPU memory accuracy. A visible stale tray file (AUD-007) is not proof that a process remains alive.

## Current measurements and target evaluation

**No Phase 9 controlled production CPU/memory/latency/soak benchmark was run.** Initial read-only requests to10000/8765 did not yield a reachable runtime in the audit environment. The audit did not replace/start the user's production configuration merely to produce a benchmark. Concurrent compilers/test hosts would also contaminate resource comparisons. No zero or prior value has been substituted for a missing measurement.

| Target | Current Phase 9 outcome | Necessary measurement |
| --- | --- | --- |
| STANDBY average machine-normalized CPU <0.5% | NOT RUN | complete backend+Agent+tray process set, no clients, stable grace/lease expiry, controlled power/display state |
| ACTIVE average CPU <2% | NOT RUN | signed phone stream and actual UI foreground, fixed sensor policy |
| aggregate private working set <500MB where feasible | NOT RUN | sum per-process private resident pages; do not sum working set and private bytes together |
| USB request RTT <20ms | NOT PHYSICALLY VERIFIED | harmless authenticated identity/status requests, >=1000 samples for useful tail estimates |
| Wi-Fi RTT <50ms | NOT PHYSICALLY VERIFIED | same endpoint/device/server on fixed LAN; record topology and signal |
| failover approximately3–5s | NOT PHYSICALLY VERIFIED | operator-marked physical disconnect/reconnect, same identity, command suspension, repeated runs |
| no sustained unexplained memory growth | NOT RUN | 15–30min smoke soak then1–2h stability; report slope/GC/handles, not just endpoint values |
| no unnecessary dGPU wakeups | NOT PHYSICALLY VERIFIED | independently reliable low-impact residency reference; zero utilization is insufficient |
| no duplicate DEVDECK processes | source checks inspected; physical lifecycle NOT RUN | start/logon/restart/crash plus owner PID/start-time inventory |

Phase8/8.5 BENCHMARK and PHASE_8_5_BASELINE documents retain historical short-window measurements. They are not independent Phase9 results; some excluded tray and all lack the required long soak/physical switching evidence. Their figures must not be presented as current acceptance of these targets.

## Reproducible benchmark protocol for closure

1. Use a release built from an identified clean revision and record hashes, runtime versions, AC/battery, monitors, hubs, selected sensors and GPU policy. Complete functional blockers first.
2. Warm the host; collect1Hz process CPU deltas, private working set/private bytes, heap, threads/handles, process count, GC/log/disk activity for ACTIVE/ECO/STANDBY/PAUSED. CPU percent is delta process CPU seconds divided by wall seconds and logical processors, multiplied by100. Keep both normalized and single-core conventions explicit.
3. Include every owned backend/Agent/tray/supervisor process once. Private bytes is committed private address space; private working set is resident private pages. Do not call either JVM heap or total working set “aggregate private working set.”
4. Use existing harmless diagnostics/status requests for RTT. Capture count, timeouts/failure rate, p50/p95/p99 and percentile method. A hardware write acknowledgement includes native latency and is a different quantity from transport RTT. Never loop macros, launch apps, media next or brightness writes as a benchmark.
5. Measure actual telemetry server interval separately from client render throttling and network delivery. Run multiple clients, repeated route switches and Android foreground/background; check one stream per lifecycle and bounded cancellation/listener/handle counts.
6. Run at least15–30min smoke and a separate1–2h soak. Report exact duration and workload. Test battery and sleep/resume physically, keeping CPU budgets subordinate to truthful unsupported/unknown status. Record diagnostic overhead with and without the collector.

No severe leak was confirmed by these short automated tests, and no long-duration stability claim is made. JVM tuning, runtime migration and aggressive GPU probing are not justified by the available Phase9 measurements.

## Phase 9.1 before/after smoke — 2026-12-03

Actual release-mode samples are retained in audit/phase91/evidence/benchmark-summary.json. Each build has one5second sample per forced STANDBY/ECO/ACTIVE mode,6seconds settling per mode and8seconds startup warm-up. Backend+Agent total machine-normalized CPU changed from0.08/0.54/0.62% to0.11/0.59/0.65%. Total working set changed from299.5/336.2/336.1MiB to288.7/317.4/327.3MiB; private committed bytes changed from329.9/355.8/354.7MiB to301.7/334.9/344.1MiB. These different memory measures are not private working set.

Profiles/listeners were isolated, LAN and device mappings disabled, GPU policy conservative, and no hardware commands issued. Tray/supervisor CPU, Android rendering, long-term growth and real transport RTT are excluded. This tiny sample demonstrates neither an optimization nor a regression; GC/cache/system noise dominates. The later final-SSE-completion guard is outside this no-SSE workload. No JVM, power-plan or GPU tuning was performed. One physical Android14 cold launch took1629ms; no percentile/frame-rate conclusion is drawn from one observation. Full-process budgets, soak and dGPU residency remain unverified. See [report and methodology](REMEDIATION_REPORT.md).
