# Phase 9.2 connection threat model

Status: implementation self-validation documented in [PHASE92_REPORT.md](PHASE92_REPORT.md); independent security re-audit required before release.

The LAN, DNS-SD records, endpoint addresses, client-supplied transport labels and ADB infrastructure are untrusted. Knowing an address, port, installation UUID or USB serial grants no DEVDECK permission. Windows owner management, Android, the public backend, USB TLS listener, internal Agent and private configuration are separate boundaries.

The existing opaque device authentication, native Android transport, Keystore storage, connection state machine, C# ADB manager and Windows supervisor are extended in place. Pairing changes because the previous code exchange issued a permanent bearer immediately and authenticated controllers could administer other controllers.

## Security protocol

1. A separately authenticated local Windows owner opens a short-lived session. A QR payload provisions an installation identity, TLS public-key pin and endpoint hints over a trusted visual channel.
2. Android validates payload size, protocol, expiry and endpoint syntax, verifies TLS identity and hostname, then submits the one-time random secret. Consuming the secret creates a pending request, never a credential.
3. Windows shows the device name, requested profile and shared verification value. Only an explicit owner approval permits a single credential claim. Expiry, restart, cancellation or rejection requires a new session.
4. Random short-lived access credentials and rotating refresh credentials belong to one registry device. Only verification hashes persist. Permission changes and revocation fence subsequent authentication and terminate subscriptions. Operations already dispatched cannot be recalled safely.
5. Discovery provides candidate addresses only. DHCP changes must preserve the cryptographic identity and hostname validation; discovered UUIDs are not proof.

## Threats and residual risks

| Threat | Required boundary/control |
| --- | --- |
| Host spoofing/MITM/mDNS forgery | Trusted visual provisioning, TLS key pin, normal hostname verification before secrets |
| Secret theft/replay/brute force | 256-bit randomness, short expiry, atomic consumption, bounded rate/session budgets, owner approval |
| Controller theft/escalation | Keystore, expiring access, rotating refresh, owner-assigned profiles, revocation, default deny |
| Browser attacks/ADB access to owner APIs | Independent DPAPI-protected owner credential, exact management listener, no Origin, no controller administration |
| Malicious macros/process requests | Existing local allowlists, validation, idempotency; FULL_CONTROL is not owner access |
| Resource exhaustion | Bounded requests, sessions, queues, streams and retries |
| Mapping races/crashes | One C# mapping owner, serialized operations, durable intent/ownership records, fail closed on ambiguity |
| Private runtime material in release | Source-only packaging, private per-user configuration, ACL/DPAPI, no runtime identity in packages |

A compromised Windows user account can access its own processes and protected material; this application cannot defend that account against itself. An authorized controller can abuse its granted actions until revoked. Frames or commands already in flight at revocation cannot be recalled. A global ADB reverse mapping cannot cryptographically attribute a particular HTTP client to a physical phone. The UI and API must disclose that limitation. A stolen QR can cause denial of pairing or a fraudulent pending request; comparing the shared verification value and approving the correct device remains necessary.

## Implementation and validation

Baseline: isolated `scripts/build.ps1` completed with exit 0 before product edits (`.tools/phase92-baseline-build.log`). Implement owner-approved pairing and credential/permission lifecycle first; then native provisioning/discovery and owner UI; then serialized USB restoration and private-network lifecycle. Run each component's focused tests followed by regression builds and Android tests. Record physical checks separately; no release readiness claim without independent re-audit.
