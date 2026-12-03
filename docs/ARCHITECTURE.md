# Phase 10 product boundaries

DEVDECK Host consists of the existing Spring service, authenticated loopback Windows Agent, native WinForms tray and PowerShell supervisor. DEVDECK Controller consists of the existing React/Capacitor/Kotlin bundle. Both install locally without mandatory cloud infrastructure. No backend rewrite or permanent browser engine is introduced.

Setup and application approval reuse the separate local-owner boundary and supervisor. Controller APIs expose safe IDs/DTOs; executable paths/arguments stay in owner-only definitions. Capability registry aggregates existing shared samples and cached provider observations, never a parallel sampler. Optional explicit owner detection is bounded. Native Host replacement scopes DNS/client state to the intended trust identity and retains one active credential profile/telemetry manager.

Application files and mutable private per-user data are separate. Schema migration validates/backups/atomically replaces configuration while preserving identity and existing workspaces. Candidate package is win-x64/framework-dependent with external runtime manifest and bundled notices. See INSTALLATION.md, COMPATIBILITY.md and RELEASE_READINESS.md for implementation limits; historical architecture notes follow.

---

# Architecture

## Phase 9.2 boundaries and ownership

The existing layered Spring/React/Capacitor/C# architecture is extended in place. DeviceCredentialStore remains the single opaque authentication/registry authority; PairingService adds a pending owner-approval state. OwnerAuthorization reuses the independent operator secret. LanLifecycle owns one optional dynamic Tomcat TLS connector and one JmDNS advertisement; it consumes cached Windows network classification through the existing authenticated WindowsAgentClient. AdbTunnelManager is the single mapping mutation authority, with IAdbCommands as the test boundary. Native Android networking, Keystore protection and the React connection manager remain shared; no second connection/auth/ADB manager is introduced.

See [THREAT_MODEL.md](THREAT_MODEL.md) and [PAIRING.md](PAIRING.md) for identity, trust, device permission and revocation boundaries. Native WinForms windows add owner QR approval, trusted devices, USB registration and LAN selection without duplicating the supervisor.


DEVDECK preserves the Java 21 Spring Boot backend, React/TypeScript dashboard and interactive .NET 10 Windows Agent. The Android APK packages the existing React app with Capacitor and adds a Kotlin native transport plugin. The browser remains a supported development client.

```mermaid
flowchart LR
  Browser[React browser on Vite] -->|same-origin proxy / HTTP| Spring[Spring Boot API]
  Android[Capacitor Android app] --> Manager[ConnectionManager and typed API]
  Manager --> Native[Kotlin native transport]
  Native -->|selected ADB reverse, loopback| USB[Spring USB listener]
  Native -->|paired Wi-Fi Network, HTTPS| WiFi[Spring LAN listener]
  USB --> Spring
  WiFi --> Spring
  Spring -->|authenticated loopback| Agent[Windows Agent on 127.0.0.1:8765]
  Spring --> OSHI[OSHI system sampler]
  Agent --> LHM[LibreHardwareMonitor sampler]
  Spring -->|shared snapshot over SSE| Native
```

## Backend

Spring's ordinary development listener stays on `127.0.0.1:8080`. Controllers use DTOs and standard `ApiResponse` envelopes. The backend owns device pairing and revocation, stable server identity, bounded command idempotency records, network TLS listener configuration and the single OSHI telemetry collector. REST reads the latest immutable sample; authenticated SSE emits the same sample to bounded clients.

The optional Wi-Fi TLS listener is created only when `DEVDECK_NETWORK_ENABLED=true`. It requires a PKCS#12 keystore and a host-assigned private LAN IP (RFC1918 IPv4 or IPv6 ULA). It binds exactly to that IP and a configured HTTPS port, default 8443. A second HTTPS connector binds only to `127.0.0.1:8444` for release APK use through ADB Reverse. These connectors use the same Spring security filters; the regular HTTP listener remains loopback-only.

The typed `WindowsAgentClient` always uses IPv4 loopback, disables proxy and redirect use, and bounds connection and response time. The Agent's authenticated internal ADB status supplies the host side of USB verification. Public diagnostics derive transport from the server-observed remote address and Agent tunnel state; client-provided transport headers are ignored.

OSHI samples CPU and network rates over actual intervals. The Agent keeps the latest LibreHardwareMonitor sensor snapshot. Unsupported or unavailable values stay null with reasons; neither API requests nor Android connection changes open hardware sensors independently.

## Android and browser clients

The Capacitor app bundles `frontend/dist` and does not use a remote `server.url`. Its minimum SDK is 24 (Android 7.0), with Android API 36 as the configured target. The app shell supports full-sensor portrait and landscape orientation. React owns the shared dashboard and state presentation; one `ConnectionManager` owns native connection checks and switches, while TanStack Query owns API data. The browser continues to use same-origin `fetch` through Vite's `/api` proxy.

For Android, the Kotlin plugin uses OkHttp and the active Android Wi-Fi `Network`'s socket factory and DNS for LAN requests. It does not bind the whole process or fall back to cellular. Pairing settings and token are encrypted together with AES-GCM under an Android Keystore key. The plugin presents only credentials-free connection status and parsed telemetry to JavaScript; bearer tokens remain native.

The central manager stores preference separately from active transport. It checks the paired stable server ID, authentication, route type and Windows tunnel state. In auto mode it chooses USB when valid, falls back to the previously paired Wi-Fi server, and requires three stable USB probes before returning from Wi-Fi. Network callbacks, app resume and a bounded exponential retry schedule prompt checks. Only one probe and one native SSE stream are active at a time. A route change closes the previous stream, increments a generation and refreshes metrics/control state. Old-generation events are discarded, browser history remains bounded to 61 samples, and the UI marks interrupted telemetry stale.

## USB transport and Windows Agent

`scripts/connect-usb.ps1` asks the operator to select exactly one authorized physical USB device. It writes that serial and DEVDECK-owned port mapping to `%LOCALAPPDATA%\DEVDECK\adb-device.json` using a same-directory replacement. The Agent polls ADB status every five seconds, verifies device authorization and the reverse mapping, restores only that selected mapping after restart/reconnect, and reports no serial to public APIs. It never turns on wireless debugging or executes user-provided ADB arguments.

Development maps device port 8080 to host port 8080 and is permitted only by the debug manifest and debug plugin on `127.0.0.1`. A release connection uses the host's loopback HTTPS port 8444. The Windows Agent itself remains on port 8765 and never listens on a LAN interface.

## Command safety and telemetry

Application launch and media actions carry a UUID idempotency key scoped to authenticated device and operation. Reusing a key with another payload returns 409. A result that becomes ambiguous is stored as unknown; a transport failure is not retried automatically. `GET /api/v1/commands/{id}?operation=...` looks up the matching result; after a process restart or retention expiry it remains unknown.

Each selected Android transport has one native SSE stream. OkHttp cancellation ends the old stream; the plugin reconnects with bounded backoff and the latest event ID. The Spring service responds with a fresh complete snapshot rather than an unbounded replay buffer. Stale notifications, auth failures and generation tags cross the bridge; samples from obsolete streams are ignored.

## Project boundaries

- `backend/`: Spring REST/SSE, security, OSHI telemetry, pairing and typed Agent client.
- `frontend/`: shared React dashboard, browser API, typed client, transport state and tests.
- `frontend/android/`: Capacitor project, Kotlin connection plugin, Android resources and Gradle build.
- `windows-agent/`: interactive-session ASP.NET Core Minimal API, device providers, telemetry and selected ADB tunnel monitor.
- `scripts/`: local setup, dev/build, ADB reverse lifecycle and certificate fingerprint helper.
- `docs/`: API, security, connection, Android, hardware, requirements and progress guides.

## Server-side automation

The Macro Engine persists acceptance and results before dispatching work. The execution UUID is the idempotency key and is independent of USB or Wi-Fi. A bounded single execution queue sequences typed actions through the established app service, Windows Agent client and local process manager. The Android and browser UI observe the same authenticated execution API using transport-generation-scoped REST polling. See [MACROS.md](MACROS.md).

## Production release

The Windows bundle serves built Vite assets from Spring on loopback and uses an interactive supervisor for Agent and backend lifecycle. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

A native tray invokes the existing lifecycle scripts. Spring owns monitoring policy and leases the existing Agent collector. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).
