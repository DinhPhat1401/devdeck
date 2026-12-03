# Phase 10.1 audit plan

Baseline: Phase10 commit 637ddeb, pushed at the owner's explicit request before audit. Verification-only: no product fixes/features, normal Windows installation/startup/firewall changes or unapproved hardware writes. Preserve all earlier reports. Isolate new harnesses/evidence under audit/phase101 and ignored workspace fixtures.

1. Inventory current revision/tree, environments, dependency/artifact versions and historical AUD-001 through AUD-011; inspect changed security boundaries independently.
2. Build a fresh current-source snapshot and run repository verification/packaging commands, then inspect APK/installer and source provenance.
3. Add isolated adversarial tests for auth/permissions/pairing/TLS/stream revocation and reproduce concrete lifecycle/diagnostic defects without side effects.
4. Use the previously selected phone only; keep installed software/data unchanged unless separately authorized. Read hardware/reference counters safely; any real control needs approval. Distinguish loopback versus physical USB/Wi-Fi evidence.
5. Measure bounded production process/latency/stability samples with a separate profile. Report unavailable references, VM/second-PC/network limitations and actual test durations.
6. Produce findings, 24 connection cases, 13 gates, targeted remediation and Vietnamese physical batches. Do not commit/push audit, publish, or enter Phase11.
