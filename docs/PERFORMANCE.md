# Performance notes

Phase 8.5 reduces idle work through leases, tiered sampling, cached memory/battery/disk readings and Agent suspension. It does not tune heap limits, collector choice or JVM thread pools. The Phase 8 measurement showed a 40 MiB used heap with substantially larger process memory, so a heap limit alone is not evidence of an overall memory improvement. Native Image remains out of scope for the release candidate because OSHI/JNA, reflection and the existing SSE/security endpoints would require independent compatibility testing.

The Agent checks a healthy selected tunnel with one scoped ADB reverse listing instead of a full enumeration plus a listing. It falls back to bounded device checks after loss. Hardware control queries still use short-lived handles and enumerate on demand because unverified caches can issue writes to a stale monitor/session. Android caches a bounded set of TLS HTTP clients, stops telemetry when hidden, retains one active subscription and uses jitter in failed route retry. Resource policy never changes a Windows power plan or ASUS profile.

See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md), [BENCHMARK.md](BENCHMARK.md), and [DIAGNOSTICS.md](DIAGNOSTICS.md).
