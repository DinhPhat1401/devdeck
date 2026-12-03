# Phase 10.1 current measurements

2026-12-03 /637ddeb. Production release artifacts, ordinary Windows user, disposable USB-only profile with **no selected phone and no LAN listener**. Three components: JVM/backend, Agent and PowerShell supervisor. **Tray excluded**, background desktop workload uncontrolled, power state not changed. Eight-second settle per mode then three five-second counter windows. These limits prevent a full-system performance guarantee. Evidence: `audit/phase101/evidence/performance.json`, `performance-summary.json`, `soak.json`; harnesses and commands in `audit/phase101/README.md`.

| Mode | Average normalized CPU | Average private working set | Samples / process count |
| --- | --- | --- | --- |
| STANDBY |0.336% |299.87MiB |3 /3 |
| ECO |0.529% |315.34MiB |3 /3 |
| ACTIVE |0.425% |310.31MiB |3 /3 |
| PAUSED |0.129% |312.35MiB |3 /3 |

The limited observed STANDBY<0.5%, ACTIVE<2% and privateWS<500MB targets are met **for these three components/windows only**. Raw evidence also records private bytes, threads, handles and JVM heap. Private working set is the Windows private counter, not total shareable working set. Baseline is only before/after this isolated stack, not a controlled whole-desktop laboratory baseline.

One measured startup:7042ms. Thirty harmless Windows HTTP loopback requests: RTT p50/p95/p99=3.6534/4.8275/10.5288ms. Twenty harmless loopback acknowledgements:3.7526/4.8704/6.684ms. Summary uses sorted nearest-rank percentiles (ceil(p*n)-1). These are **not physical USB or Wi-Fi** request measurements, do not establish<20/<50ms route targets, and do not measure3–5sec failover. Actual telemetry samples/timestamps exist, but no controlled physical-route interval/jitter acceptance is claimed.

ECO soak183.92sec /36 samples: JVM heap36,370,760→45,926,712 bytes; committed77,594,624 constant. Backend private bytes319,135,744→319,078,400 and handles752→830; Agent32,624,640→39,550,976 and handles521→535; supervisor55,205,888→51,331,072 and handles679→653. Growth is observed; this run cannot establish a leak, absence of unexplained sustained growth, or long-duration stability. Three owned processes remained in measured samples; no assertion about all possible duplicate-runtime failures.

Current `scripts/benchmark-host.ps1:16` fails production authentication with its legacy browser secret (actual401); an owner-issued short-lived loopback browser grant succeeds200. This is **RA-101-001**, not permission to re-enable static production credentials. Measurements above used the isolated audit harness with the correct bounded grant; no product script fix was applied. Preference restoration was verified.

Still required: all-component Tray-inclusive controlled baseline and5+minute windows;2–8hour soak; real selected USB/Wi-Fi RTT/ACK/telemetry/failover; repeated physical switches; background Android; battery/IDE workload; sleep/resume; disk-write counters and reliable low-impact dGPU residency reference. No power plan, EC, fan curve or voltage was changed. See Vietnamese physical guide batches7–8. Do not infer GPU sleep from null readings.

---

# Historical benchmark methodology

The command recommendation below predates RA-101-001 and is historical. Use the current limitation and controlled remediation plan above before running production benchmarks.

Use the same interactive Windows account, release builds, power conditions and background workload. Run Phase 8 and the RC on separate isolated data roots using the same loopback addresses. Wait before sampling. Run scripts/benchmark-host.ps1 for STANDBY, ECO and ACTIVE. It restores the original preference and does not run real macros or hardware actions. CPU is normalized against all logical processors. Values are short-window samples, not a guarantee for prolonged operation. Operating-system working set includes shareable pages.

The measured Phase 8 idle baseline was 0.29% Spring CPU and 0.08% Agent CPU, with working sets of 274,100,224 and 73,707,520 bytes. See [PHASE_8_5_BASELINE.md](PHASE_8_5_BASELINE.md). A previous physical Phase 8 USB run measured 44/67/67 ms RTT p50/p95/p99 from 12 probes. Browser or Windows loopback results cannot be substituted for physical USB/Wi-Fi measurements.

Use the connection benchmark for a harmless diagnostic acknowledgment, round-trip percentiles and telemetry cadence. An operator marker measures elapsed time to a verified alternative route; record the marker protocol when interpreting the result. Measure sustained growth, battery operation and GPU power state separately. Targets are below 0.5% machine CPU in STANDBY, below 2% in ordinary ACTIVE monitoring, and lower latency without security changes.

## Observed RC results

The Windows release candidate ran on AC, in the same dedicated USB-only loopback smoke profile, with no authenticated phone attached during the host measurements. There were two ten-second windows per forced mode, with a six-second settle before each mode. The old baseline used one ten-second idle window. Background traffic and thermal state were not controlled. Tray was not included in the aggregate because it was not running for either host sample.

| Run | Mean CPU, Spring plus Agent | Mean combined total working set |
| --- | ---: | ---: |
| Phase 8 idle | 0.37% | 331.7 MiB |
| Phase 8.5 STANDBY | 0.17% | 302.2 MiB |
| Phase 8.5 ECO | 0.48% | 353.2 MiB |
| Phase 8.5 ACTIVE | 0.47% | 340.4 MiB |

The count stayed at zero throughout forced STANDBY. It advanced to nine at the second ECO sample and to 37 at the second ACTIVE sample. The first and second standby heap readings were about 26.6 and 28.6 MiB used, with 84 MiB committed. The old idle snapshot had about 39.9 MiB used and 82 MiB committed. Detached RC readiness was measured once at 9.13 seconds. The short sample does not establish a sustained memory trend or reliably rank ECO and ACTIVE CPU, which vary with warm-up.

The physical Android 14 phone installed and launched the debug RC. The first RC pairing/benchmark attempt timed out while the phone was locked. Physical Wi-Fi/failover, battery-only usage, workload with an IDE, sleep/resume, GPU power residency and long-running stability are separate pending scenarios.
