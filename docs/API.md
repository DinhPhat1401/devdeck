# API

## Phase 9.2 pairing, owner and permission API

The [v2 protocol and scope table](PAIRING.md) supersede earlier permanent-code exchange examples. Public native TLS routes: POST /api/v1/pairing/exchange {sessionId,pairingCode,deviceName,requestedProfile}; POST /api/v1/pairing/claim {requestId,ticket}; POST /api/v1/pairing/refresh {deviceId,refreshToken}. Exchange returns a pending request, not credentials. Claim returns PENDING until a separately authenticated owner approves, then a single device/access/refresh grant. Replays, rejection and expiry return 410; invalid refresh returns 401. All API write bodies are capped at 64 KiB. Responses are not cacheable.

Owner-only routes on the normal management loopback listener: POST /api/v1/local/pairing/open; GET /api/v1/local/pairing/pending; POST /api/v1/local/pairing/{id}/decision {approve,profile}; POST /api/v1/local/pairing/cancel; GET /api/v1/local/devices; PUT /api/v1/local/devices/{id}/profile {profile}; POST /api/v1/local/devices/{id}/revoke; GET/PUT /api/v1/local/lan (PUT {enabled,interfaceId}); POST /api/v1/local/browser-session. These require the protected operator credential and reject Origin headers or alternate listeners, including the USB TLS listener. Legacy /local/pair returns 410 after owner authentication. Controller /pairing/devices administration is denied. POST /api/v1/pairing/self/revoke can revoke only the authenticated device.

Agent-only local routes add GET /internal/adb/devices, POST /internal/adb/register {serial,devicePort,hostPort}, POST /internal/adb/disconnect and GET /internal/network/interfaces. These never form public controller APIs. Connection status adds permissionProfile and usbClientAttribution. SSE keeps the existing flat metrics schema and authenticated completion-dispatch fence, and ends at access expiry, revocation or permission change.


| Method and path | Port | Access | Result |
| --- | --- | --- | --- |
| GET /api/v1/health | 10000 (also via 5173 in development) | Public on loopback | 200 with the public response envelope |
| GET /actuator/health | 10000 | Public on loopback | Spring Actuator status without component details |
| GET /internal/health | 8765 | Internal bearer token | 200 with `{"status":"UP"}` |

## Public response

```json
{"success":true,"message":"Backend is available","data":{"status":"UP"},"errors":[],"httpStatus":200}
```

Failures carry the actual HTTP status, `success: false`, a message, null data and an array of errors. Field validation errors contain the field name and constraint message. Requests denied by the security filter return 403. Framework diagnostics and internal Agent responses have separate contracts.

## Internal authentication

Send the session credential in the Authorization header. Missing or incorrect credentials return 401 with a Bearer challenge. The Agent requires a configured credential at startup.

```powershell
Invoke-RestMethod http://127.0.0.1:8765/internal/health -Headers @{ Authorization = "Bearer $env:DEVDECK_AGENT_TOKEN" }
```

## Server-sent events

Phase 9.1 contract: `telemetry` JSON data is the **flat Metrics v1 object**, matching `GET /api/v1/system/metrics` response `data`. Its top-level fields are `sampledAt`, `cpuPercent`, `memory`, `disks`, `batteries`, `networks`, `uptimeSeconds` and `hardwareSensors`. It has no ApiResponse envelope or `{info, metrics}` wrapper. The shared fixture is `contracts/telemetry-metrics-v1.json`; Java serialization and browser/native parser regressions consume it. Invalid stream payloads are rejected and mark telemetry stale.

Streams belong to the authenticated device principal. Registration shares a lock with revocation; successful revocation closes that device's existing streams and fences queued delivery. Bytes already transmitted cannot be recalled. New/reconnecting requests authenticate again. The normal 120-second stream lifetime remains independent of revocation.

`GET /api/v1/system/events` requires the device bearer token and returns `text/event-stream`. It publishes the same immutable snapshot as `GET /api/v1/system/metrics` about once per second. Use the `telemetry` event ID as a monotonically increasing reconnect cursor. The response advertises a 3-second retry. Reconnect requests may send `Last-Event-ID`; the backend resynchronizes with the newest complete snapshot instead of retaining an unbounded replay log. A `stale` event signals a stopped/stale collector and the connection closes so the client can reconnect. Disconnected senders are removed, the number of concurrent clients is bounded, and a saturated sender queue drops old snapshots in favor of newer ones.

The `metrics.hardwareSensors` metric contains the Agent sample timestamp, discovered sensor readings and a capability map. Each reading includes its stable sensor identifier, hardware identifier/name/type, category, unit, nullable value, availability and sample timestamp. Capability entries for `cpuTemperature`, `gpuTemperature`, `gpuUtilization`, `gpuMemoryUsage`, `cpuFanRpm`, `gpuFanRpm`, `clockSpeed` and `power` include an availability status and explanatory reason when unavailable. The Agent may return fewer physical sensors than capability categories.

## Authenticated backend endpoints

All five routes require an Authorization header containing a Bearer device token. Success returns HTTP 200 with the standard envelope. The Agent credential is independent.

| Method and path | Response data |
| --- | --- |
| GET /api/v1/system/info | Hostname, OS description, CPU model, logical and physical core counts |
| GET /api/v1/system/metrics | UTC sample timestamp, CPU percentage, RAM total and available bytes, mounted local volume capacity and used bytes, battery percentage and charging state, interface receive/send bytes per second, system uptime in seconds, latest Agent hardware-sensor snapshot |
| GET /api/v1/system/capabilities | Map of information and metric groups to their latest availability |
| GET /api/v1/apps | Array of id, name, icon and enabled status. Includes disabled entries. |
| POST /api/v1/apps/{id}/launch | Null data and launch dispatch acknowledgement. Send an empty body, omit query parameters, and include an `Idempotency-Key` UUID. |

Metric groups and individually nullable measurements use `{"status":"unavailable","value":null}` or `{"status":"available","value":...}`. A network interface may exist while its first transfer rate is unavailable. Rates of zero represent an observed idle interval. When the collector has yet to publish or its latest snapshot is over ten seconds old, the three system routes return 503.

Launch returns 400 for malformed IDs or extra input, 401 for missing/incorrect credentials, 403 for disabled entries, 404 for unknown IDs and 503 if the configured target cannot start. A successful dispatch does not confirm that a window appeared.

```powershell
$headers = @{ Authorization = "Bearer $env:DEVDECK_DEVICE_TOKEN" }
$api = 'http://127.0.0.1:10000/api/v1'
Invoke-RestMethod "$api/system/metrics" -Headers $headers
Invoke-RestMethod "$api/apps" -Headers $headers
$commandId = [Guid]::NewGuid().ToString()
Invoke-RestMethod "$api/apps/editor/launch" -Headers ($headers + @{ 'Idempotency-Key' = $commandId }) -Method Post
```

## Local application registry

The default file is `~/.devdeck/apps.json`. Override its path with `DEVDECK_APPS_FILE`. The backend creates an empty JSON array on first startup using an atomic move. Only the local operator edits the file. Prepare changes in a sibling temporary file, atomically replace the destination and restart the backend to load them. Invalid JSON, invalid targets and duplicate IDs stop startup.

```json
[
  {"id":"editor","name":"Notepad","icon":"notebook","executable":"C:\\Windows\\System32\\notepad.exe","arguments":[],"enabled":true},
  {"id":"docs","name":"Spring Docs","icon":"book","url":"https://docs.spring.io/","arguments":[],"enabled":false}
]
```

IDs are 1–64 lowercase ASCII letters, digits, hyphens or underscores, starting with a letter or digit. Set one target per entry. Executables use absolute local .exe paths and a fixed array of argument strings. URL entries require an HTTPS host and accept no arguments or embedded credentials.

## Windows controls

The authenticated device API proxies these operations to the loopback-only Windows Agent using the independent `DEVDECK_AGENT_TOKEN`.

| Method and path | Result |
| --- | --- |
| GET /api/v1/audio | Active playback devices, current default device ID, verified volume from 0 to 100 and mute state |
| PUT /api/v1/audio/volume | JSON `{"volume":0..100}`; Agent reads state back before success |
| PUT /api/v1/audio/mute | JSON `{"muted":true|false}`; Agent reads state back before success |
| GET /api/v1/displays | Detected internal and external displays, current brightness, safe minimum, writable capability and availability reason |
| PUT /api/v1/displays/{id}/brightness | JSON `{"brightness":minimum..100}`; Agent reads WMI or DDC/CI state back before success |
| GET /api/v1/audio/sessions | Active per-application playback sessions and individual volume/mute state |
| PUT /api/v1/audio/sessions/{id}/volume | JSON `{"volume":0..100}` for a current opaque session ID; Agent reads it back |
| GET /api/v1/microphone | Default Communications capture endpoint and mute capability/state |
| PUT /api/v1/microphone/mute | JSON `{"muted":true|false}`; Agent reads it back |
| GET /api/v1/media | Interactive-session media-key capability |
| POST /api/v1/media/{play-pause\|next\|previous} | Sends a fixed Windows media key; response says `sent`, but cannot confirm player state |
| GET /api/v1/performance | G-Helper process/version/config capability and supported profiles |
| POST /api/v1/performance/profile | JSON `{"profile":"silent\|balanced\|turbo"}`; result distinguishes unavailable, sent and confirmed |
| GET /api/v1/controls/capabilities | Availability and reason for audio sessions, microphone mute, media keys, G-Helper profiles and external display brightness |

Agent routes use the same paths below `/internal` on port 8765, plus `GET /internal/hardware/sensors`. Configure `DEVDECK_MIN_BRIGHTNESS` from 1 to 100, default 15; it applies to internal and external display writes. The Spring to Agent client connects only to IPv4 loopback, disables proxies and redirects, and uses bounded connect and read timeouts. Connection loss returns HTTP 503 in the normal response envelope. Unsupported/read-only displays stay visible without an enabled slider. Dashboard audio polling reflects Windows default-device changes within about two seconds.

```json
{"devices":[{"id":"device-id","name":"Speakers"}],"defaultId":"device-id","volume":83,"muted":false}
```

Display responses contain opaque 24-character IDs, `kind` (`internal` or `external`), a display name, nullable brightness, writability, safe minimum and a reason when unavailable. Internal-panel control uses WMI. External brightness is offered only for active external outputs whose monitor reports continuous VCP 0x10 support; updates use Windows low-level monitor configuration APIs and are accepted only after a read-back check. DDC/CI behavior varies by monitor, dock and adapter and requires physical validation. The Agent returns 400 for invalid values, 404 for unknown IDs, 409 when a supported operation cannot be applied or verified and 503 for native device errors.

Audio session IDs are opaque hashes scoped to the current default playback endpoint and active session instance. The Agent never accepts an application path or command. Session volume and microphone mute are read back before the backend reports the resulting state. Session controls can disappear when the app or endpoint changes; a stale ID returns 404.

G-Helper profile commands are available only when G-Helper runs in the current interactive session, the installed file version exactly matches `DEVDECK_GHELPER_VERIFIED_VERSION`, and its settings match the documented F16/F17/F18 mapping and modifiers. Set that environment value only after locally confirming the installed version and hotkey support. DEVDECK does not infer an active profile from the command. A response with `status: "sent"` and `confirmed: false` means Windows accepted the input sequence, not that the laptop changed modes. If the process, version, configuration or input check fails, no hotkey is sent.

The Agent media command uses fixed Windows play/pause, next and previous virtual keys in the signed-in session. Its response is a dispatch result only; the active media player may ignore the command.

## Android pairing and connection diagnostics

`POST /api/v1/pairing/exchange` is the only public pairing route. It accepts a short-lived single-use code over the explicitly selected local/HTTPS route and returns the device ID, one-time token, stable server ID and server name. The server stores only the token hash. Pairing codes are rate-limited and expire ten minutes after backend startup.

| Method and path | Access | Response |
| --- | --- | --- |
| POST `/api/v1/pairing/exchange` | One-time pairing code | New `deviceId`, bearer `token`, `serverId`, and `serverName` |
| GET `/api/v1/pairing/devices` | Paired bearer token | Registered device IDs and creation times, no token hashes |
| POST `/api/v1/pairing/devices/{id}/revoke` | Paired bearer token | Revokes that credential; a revoked token then receives 401 |
| GET `/api/v1/connection/status` | Paired bearer token | Stable server identity, server name/version, authenticated state, server-derived transport, Agent tunnel state, timestamp and backend status |
| GET `/api/v1/connection/health` | Paired bearer token | Authenticated backend availability |
| GET `/api/v1/connection/capabilities` | Paired bearer token | Configured Wi-Fi listener, current USB tunnel availability, native SSE and pairing support |
| GET `/api/v1/commands/{id}?operation=app.launch\|media.command` | Paired bearer token | `pending`, `completed` or `unknown` for that device, operation and command UUID |

The status endpoint derives USB only from a loopback request, a non-legacy paired device credential and the Agent's selected reverse-tunnel status. It reports Wi-Fi for a request that arrived on the explicit HTTPS LAN listener. Arbitrary client headers do not select the transport. Serial numbers and credentials are never returned.

## Optional TLS listeners

The default backend stays on `127.0.0.1:10000`. Set `DEVDECK_NETWORK_ENABLED=true`, `DEVDECK_WIFI_BIND_ADDRESS` to an assigned private LAN address, and `DEVDECK_TLS_KEYSTORE`, `DEVDECK_TLS_KEYSTORE_PASSWORD` and optional `DEVDECK_TLS_KEYSTORE_TYPE` to enable two additional TLS listeners: Wi-Fi HTTPS on `DEVDECK_WIFI_PORT` (default 8443) and loopback USB HTTPS on `DEVDECK_USB_PORT` (default 8444). The configured certificate SAN must include the Wi-Fi address/name and `127.0.0.1`. `DEVDECK_CERTIFICATE_SHA256` is included in diagnostics; verify the certificate's actual SHA-256 leaf fingerprint with `scripts/get-cert-fingerprint.ps1` and enter that fingerprint during Android pairing. Never use a public/wildcard bind address.

## Idempotent side effects

The Android and browser clients generate UUIDs for application-launch and media POST operations. Include `Idempotency-Key` in the request. The backend scopes the key to the authenticated device and operation and binds it to the payload. Same-key/same-payload duplicates return the saved result; a different payload returns 409. An unknown or failed operation is not re-executed. The in-memory record limit is 500 with a 30-minute retention period; after backend restart or expiry, status is `unknown` and must not be treated as permission to repeat the action.

The existing authenticated `system/events` SSE contract remains the source of hardware snapshots. Native Android consumes it with one OkHttp event source on the selected transport, reconnects with the latest event ID and ignores obsolete connection generations. See [connectivity lifecycle](CONNECTIVITY.md) for failover details.

## Phase 6 automation

All routes require the device bearer credential and use the standard envelope.

| Method and path | Result |
| --- | --- |
| GET /api/v1/macros | Shared macro definitions |
| POST /api/v1/macros | Create a definition (201) |
| PUT /api/v1/macros/{id} | Replace a definition |
| DELETE /api/v1/macros/{id} | Remove a definition |
| POST /api/v1/macros/{id}/execute | Accept execution (202) |
| GET /api/v1/workspaces | Locally configured workspace profiles |
| POST /api/v1/workspaces/{id}/activate | Accept execution (202) |
| GET /api/v1/executions | Execution history for the current credential |
| GET /api/v1/executions/{id} | State, progress, step and result list |
| POST /api/v1/executions/{id}/cancel | Cancel a queued execution or request cooperative cancellation |
| GET /api/v1/processes | Approved process IDs, state, permitted output and health |
| POST /api/v1/processes/{id}/{operation} | Accept start, stop or health action (202) |

Execution, activation and process dispatch require a UUID Idempotency-Key. For an ambiguous acknowledgement, query the execution by the same UUID. The existing command status endpoint also supports macro.execute, workspace.activate, process.start_managed_process, process.stop_managed_process and process.check_service_health. A key collision with another operation, target, or device returns 409. Unavailable capabilities are reported in step results. Unknown executions return 404 to the current credential. Step identifiers are unique within a definition.

| Action | Parameters |
| --- | --- |
| LAUNCH_APP, OPEN_URL | targetId from the app registry, matching executable or HTTPS link type |
| SET_VOLUME | value (0–100) |
| SET_APP_VOLUME | targetId (current audio session ID), value (0–100) |
| SET_BRIGHTNESS | targetId (display ID), value (1–100, subject to device floor) |
| SET_MICROPHONE_MUTE | muted (boolean) |
| SET_PERFORMANCE_PROFILE | profile (silent, balanced, turbo) |
| MEDIA_PLAY_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS | Empty object |
| DELAY | milliseconds (0 through step timeout) |
| START_MANAGED_PROCESS, STOP_MANAGED_PROCESS, CHECK_SERVICE_HEALTH | targetId from the local process catalog |

Each definition includes id, name, timeoutMs and steps. Each step includes id, type, parameters, timeoutMs and continueOnError. For complete JSON examples and state rules, see [MACROS.md](MACROS.md).

## Dashboard layout and widget catalog

Authenticated GET /api/v1/dashboard returns the shared layout. PUT /api/v1/dashboard replaces it with a validated definition whose revision matches the last read value. Both return the saved definition. A conflicting revision returns 409. Version 2 definitions contain version, revision, workspaces, pages and widgets. The version 1 migration supplies one-cell dimensions when width and height are absent. See [DASHBOARD.md](DASHBOARD.md) for storage and limits. Application catalog items include kind (application or website) so widgets can distinguish the two approved launch target types.

## Production release

Production adds authenticated POST /api/v1/connection/ack for harmless diagnostic acknowledgements. Local operator pairing and shutdown require a separate bearer and the Windows loopback HTTP port. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

Authenticated GET /api/v1/system/diagnostics reads runtime counters. GET /api/v1/system/events accepts demand=active or eco. Loopback operator monitoring requests require the existing separate operator bearer. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).


## Phase 10 capability and local-owner setup APIs

GET /api/v1/system/capability-registry: authenticated monitoring read, version1 stable IDs/states/reasons/timestamps plus hardwareStatus. Device permissions may yield PERMISSION_REQUIRED while preserving hardware status. Reads use shared telemetry and Agent observations, not request-driven sampling.

Separately owner-authenticated loopback management (never a Controller grant): GET /api/v1/local/setup/capabilities; POST /api/v1/local/setup/capabilities/probe (bounded read-only detection); GET /api/v1/local/applications; GET /api/v1/local/applications/discover; PUT /api/v1/local/applications with {revision,application:{id,name,icon,executable,url,arguments,enabled}}. Exactly one executable or HTTPS URL is required. Definitions/counts/bytes/arguments are bounded; stale disk/memory revision returns409 and leaves definitions unchanged. Only these owner DTOs expose paths. Public GET /apps summaries add availability; missing executable disables launch UI.

Agent internal GET /internal/capability-registry, POST /internal/capability-registry/probe and GET /internal/applications/discover retain existing authenticated loopback enforcement. Six capability states are SUPPORTED, UNSUPPORTED, TEMPORARILY_UNAVAILABLE, PERMISSION_REQUIRED, DISABLED_BY_CONFIGURATION, UNKNOWN. Sensor numeric availability remains the existing null/status contract.
