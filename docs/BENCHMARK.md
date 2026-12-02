# Benchmark methodology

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
