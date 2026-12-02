# Resource management

AUTO selects ACTIVE for a high-frequency authenticated SSE subscription, ECO for only low-frequency streams or a recent verified client lease, and STANDBY after the idle grace expires. A client contact lease expires after ten seconds. The idle grace defaults to 20 seconds. A subscriber disconnect is detected through writes, emitter callbacks and a bounded SSE lifetime. Android reconnects the stream when it closes. Monitor preference is local operator state, separate from USB and Wi-Fi preference.

The operator can select AUTO, ACTIVE, ECO, STANDBY or PAUSED using the tray or scripts/monitor.ps1. The preference persists atomically. Manual ACTIVE and ECO deliberately collect even without a viewer. Manual PAUSED and STANDBY stop nonessential sampling; authenticated controls and the macro engine remain available. No macro currently depends on the telemetry snapshot, so its control operations are unaffected.

| Data | ACTIVE | ECO |
| --- | ---: | ---: |
| CPU and network deltas | approx. 1 s | approx. 3 s |
| Memory | 1 s | 5 s |
| Agent sensors | 2 s | 5 s |
| Battery | 10 s | 30 s |
| Disks | 45 s | 60 s |
| Static system identity | cached up to 60 s | cached up to 60 s |

The existing Spring scheduler reconciles state without hardware calls while inactive. CPU/network baselines reset on suspend. Hardware demand is pushed from Spring to the Agent with a 16-second lease; loss of Spring causes Agent sampling to stop. The Agent closes its provider in STANDBY and PAUSED. A single synchronous sampler per provider avoids overlapping expensive calls. Slow sensors can lengthen actual intervals. REST reads cached results. Inactive or stale readings are unavailable and connected SSE readers receive a stale notification. Optional eco streams receive no more than one new snapshot every 2.5 seconds when an ACTIVE viewer is also present.

Set JVM properties devdeck.monitor.grace-ms, devdeck.monitor.lease-ms, devdeck.monitor.active-ms, devdeck.monitor.eco-ms and devdeck.monitor.battery-eco in the host configuration environment using Spring's property naming conventions. The active and eco sampling floors are 900 and 2500 ms. Portable builds set a dedicated preference file. Automatic ACTIVE is reduced to ECO on battery when a verified power status is available. A manual mode is an explicit override.

Set DEVDECK_GPU_POLICY to AUTO, ALWAYS_ENABLED or DISABLED. AUTO and DISABLED omit GPU groups because no low-impact vendor-specific enumeration method was verified. ALWAYS_ENABLED explicitly opts in during ACTIVE/ECO, including on battery, and releases GPU resources during standby or pause. Legacy DEVDECK_POLL_GPU_SENSORS=true maps to the opt-in when a policy is absent. DEVDECK_POLL_MOTHERBOARD_SENSORS remains an independent operator opt-in. Disabled telemetry does not imply a sleeping GPU.
