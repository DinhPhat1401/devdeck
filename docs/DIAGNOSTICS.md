# Runtime diagnostics

Open Diagnostics in the dashboard to read live resource mode, authenticated activity leases, SSE count, cached sensor counts, power, GPU policy, JVM and Agent metrics and route information. The dashboard requests diagnostics every ten seconds while mounted, subject to connection/foreground state; it does not create a sensor demand. Agent process CPU is unavailable for the first observation because it uses a time delta. The two process IDs refer only to DEVDECK components and are not included in connection export.

Windows diagnostics.ps1 measures verified process CPU, private bytes and total working set. Working set includes shareable memory; it is not private working set. The host benchmark adds threads, uptime and JVM heap/collection counters. The tray reads the supervisor's sanitized state file and runs the existing scripts on demand. USB status means authenticated contact reported by Spring, not a charging cable or an ADB device listing.

Troubleshoot startup or Agent health in the bounded Windows logs. Open a command terminal only when collecting details with the scripts. Check the [production guide](PRODUCTION.md) for authentication, TLS and transport issues.
