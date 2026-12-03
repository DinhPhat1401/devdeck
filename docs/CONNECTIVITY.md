# Android connectivity and pairing

## Phase 9.2 current connection contract

See [PAIRING.md](PAIRING.md) for protocol v2 and migration. One C# Agent owns ADB mutations. Scripts delegate registration/disconnection to its authenticated loopback API; normal restoration never prompts. The Agent validates the selected serial with ADB's USB transport filter, writes an intent before creation, verifies exact mappings and commits ownership atomically. Unowned, conflicting or crash-ambiguous existing mappings fail closed; never run global reverse removal or kill the shared ADB server. Healthy checks use one scoped reverse query every five seconds; disconnected checks back off to at most 30 seconds. Registration and shutdown share serialized operations and an exclusive profile lease. A changed mapping is left untouched.

LAN is disabled until a local owner selects a Windows PRIVATE adapter in the tray. The saved adapter identity survives DHCP; a separate background worker rebinds only the LAN TLS connector and DNS-SD advertisement. USB TLS remains independent. The Agent checks Windows network classification every three seconds; the backend reconciles every three seconds plus bounded internal request time. This is bounded polling, not an instantaneous profile-change guarantee. Public/unknown/unavailable adapters and Agent failures disable LAN. Discovery advertises only public metadata under _devdeck._tcp.local.; it does not authorize controllers.

Native Android sockets/DNS stay on its Wi-Fi Network without requiring Internet validation or silently changing Wi-Fi/cellular settings. AUTO_USB_FIRST, USB_ONLY, WIFI_ONLY, hysteresis, generation fences and one active telemetry stream remain. Pending requests have a dispatch age limit and check the active route generation after refresh; commands are not replayed on reconnection. A global ADB mapping cannot prove the identity of an exact HTTP client: API field usbClientAttribution explicitly reports UNAVAILABLE_GLOBAL_TUNNEL_ONLY.


## Topology and ports

| Route | Android destination | Windows endpoint | Default use |
| --- | --- | --- | --- |
| Browser development | Vite origin `127.0.0.1:5173` | Spring `127.0.0.1:10000` through Vite proxy | Browser only |
| Android debug USB | `http://127.0.0.1:10000` | Spring loopback `127.0.0.1:10000` through ADB Reverse | Development APK only |
| Android release USB | `https://127.0.0.1:8444` | Spring loopback TLS connector | Optional, explicitly enabled |
| Android paired Wi-Fi | `https://<paired-host>:8443` | Spring TLS connector on one assigned private LAN address | Optional, explicitly enabled |
| Agent | Not exposed to Android | `127.0.0.1:8765` | Spring-to-Agent only |

The phone does not connect to the Agent. Spring remains the only client of the authenticated Agent API. Only the HTTPS LAN listener can accept remote Wi-Fi traffic; the standard backend and Agent listeners remain loopback.

## Pairing protocol

1. A trusted operator starts Spring with a random one-time pairing code; the development launcher creates a 24-byte random URL-safe code and shows it in the private console. It expires ten minutes after session start and accepts one successful exchange. Spring persists only the code's SHA-256 digest and absolute expiry using an atomic local state-file replacement, preserving single-use behavior across backend restarts. Failed attempts are limited by source address.
2. The phone sends that code to `POST /api/v1/pairing/exchange`. Development pairing uses only the debug build and USB loopback HTTP. Release pairing uses HTTPS and a separately provisioned certificate SHA-256 fingerprint.
3. The backend creates a random 256-bit bearer token, persists only its SHA-256 digest with a device ID, and returns the token once with the stable server ID/name.
4. The Android plugin encrypts the token, server ID, device ID, approved URLs, preference and certificate pin with AES-GCM under Android Keystore. React receives only the server display name/ID.
5. Every later route probe authenticates to `/api/v1/connection/status`, compares the same paired server ID and verifies the server-derived route. USB additionally requires a loopback request from that paired device and the Agent's selected physical ADB tunnel. Wi-Fi requires the paired TLS endpoint and an Android Wi-Fi network.
6. Unpair attempts to revoke the saved device ID on the available authenticated route(s), then deletes the local ciphertext and Keystore key. If no route is available, the UI says that remote revocation was not confirmed. Revoke it later from an authenticated device-management request.

The server identity file is persisted under the DEVDECK user data directory. Back it up with the local configuration when identity continuity is required. Replacing/deleting it creates a different server identity; the phone will refuse to trust it until paired again.

## USB selection and ADB Reverse

`scripts/connect-usb.ps1` filters emulators and wireless ADB serial forms, lists authorized physical candidates, and asks the operator to select exactly one. It checks whether the dedicated phone port already maps elsewhere, establishes and verifies only the DEVDECK port mapping, then atomically saves the chosen serial/ports under `%LOCALAPPDATA%\DEVDECK\adb-device.json`. Development defaults to `10000 → 10000`; production release TLS uses `8444 → 8444`.

The Agent background manager reads that selection and checks ADB authorization and tunnel state every five seconds. It restores only the saved selected device's exact reverse mapping after ADB or USB restarts. It does not silently choose a replacement if multiple devices are attached. `check-usb.ps1` reads state; `disconnect-usb.ps1` removes only the exact mapping marked as DEVDECK-owned and clears the saved selection. The Agent's authenticated internal `/internal/adb/status` never returns serial numbers. ADB server management remains local and is not exposed as a public backend operation.

Never enable Android wireless debugging as part of this workflow. Confirm the cable supports data and the phone's USB debugging prompt was approved. Charging or an ADB transport entry alone is not enough; the backend only returns `transport: USB` after the Agent verifies the selected reverse map.

## Wi-Fi route

Wi-Fi setup is manual; no network scanning or unknown-server auto-authentication is performed. Enter the paired host/IP/port and provisioned SHA-256 fingerprint on the Connection page. The native plugin chooses a Wi-Fi `Network` with `ConnectivityManager`, uses that network's socket factory and DNS for the request, and retains the normal process network for USB loopback. It does not require validated Internet, switch Wi-Fi on, alter system network settings or fall back to cellular.

The certificate's SAN must include the exact entered Wi-Fi host/IP. The same certificate must include `127.0.0.1` for release USB. TLS leaf fingerprint pinning is checked in addition to normal hostname verification. Address changes, wrong identity, invalid certificate and revoked device token are rejected. Certificate rotation requires a newly trusted fingerprint and re-pairing.

The backend exposes TLS connectors only when explicitly enabled with a PKCS#12 file, private address and password. It rejects wildcard, loopback and public IP binds. Configure a private-profile Windows Firewall rule for port 8443 and the trusted local subnet. Port 8444 remains loopback-only. The Vite API proxy is a development convenience, not the Android transport.

## Automatic selection and lifecycle

| Preference | Selection |
| --- | --- |
| `AUTO_USB_FIRST` | Verified USB first; otherwise the paired Wi-Fi server. On return from Wi-Fi, switch back after three consecutive verified USB probes. |
| `USB_ONLY` | Verified USB only; offline when the tunnel is missing or unauthorized. |
| `WIFI_ONLY` | Verified paired Wi-Fi only, even if USB is connected. |

At start, the manager loads encrypted configuration, observes Wi-Fi availability, and single-flights route probes. Its heartbeat interval is about two seconds. A request has a two-second native connect bound and the backend checks both configured routes. Failed attempts use exponential delay from one to thirty seconds. These are implementation settings; physical switching/failover latency has not been measured on a phone.

When the route changes, the current route is marked switching and commands are gated. The old SSE source is cancelled; a connection generation changes; then the new route is activated and metrics/control queries refresh. App background pauses stream/heartbeat work; resume reprobes. Network changes and sleep/resume trigger a check. Old generation events are ignored. No side effect is replayed after a timeout; app launch/media results remain unknown until command status is checked.

Each native selection owns one SSE `EventSource`. Reconnects are bounded and send the last event ID, while Spring provides a fresh complete shared snapshot rather than an unbounded event log. React retains at most 61 chart samples and displays stale telemetry after stream interruption.

## Diagnostics and tests

`GET /api/v1/connection/status` reports server ID/name/version, authenticated status, server-derived `USB`, `WIFI` or `LOOPBACK`, tunnel/Agent state and timestamp. It never trusts an `X-Transport` header and never exposes the serial. `GET /api/v1/connection/capabilities` reports whether HTTPS Wi-Fi is configured and whether the Agent currently confirms an ADB tunnel.

Commands that can cause side effects carry an `Idempotency-Key` UUID. The backend scopes command results by device + operation + payload; repeated IDs with different payloads return 409. `GET /api/v1/commands/{id}?operation=app.launch|media.command` reports pending/completed/unknown. The store is in-memory and bounded to 500 entries/30 minutes; a backend restart makes old outcomes unknown.

Automated checks cover route preference/hysteresis, Wi-Fi fallback, strict route authentication and server ID, single-flight probes, stale generation rejection, reconnect backoff, ADB serial filtering/authorization states, pairing and revocation, command idempotency/ambiguity and the responsive browser Connection page. Android device, LAN certificate and physical transport behavior still require the checklist in `HARDWARE.md`.

## Production release

Production USB HTTPS can run without a LAN listener. Use the connection benchmark to record real RTT and operator-marked failover intervals. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

The native client reuses bounded TLS clients and scopes streams by route and subscription generation. Stable Agent reverse verification avoids repeated broad enumeration. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).
