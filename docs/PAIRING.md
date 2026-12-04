# Pairing — current candidate and verification limits

Phase11 uses the existing protocol-v2 trust/owner boundary without changes. Version1.10.0-rc.1/code12 is not a signed stable APK. Existing-install native tests and isolated TLS/owner/revoke fixtures passed; exact fresh APK human QR, physical Wi-Fi/DHCP/failover and clean installation are NOT VERIFIED. Secure credentials/identity must not be reset to make tests pass. No ordinary FULL_CONTROL device may approve pairing. See FINAL_SECURITY_VALIDATION.md and PUBLICATION_CHECKLIST.md; historical Phase10 behavior below remains the design reference.

# Phase 10 Controller first run and changing Hosts

With no trusted native Host, Controller opens Connection setup. QR scanning and manual full trusted payload are supported; discovery/manual private addresses are untrusted routing hints only. Windows Tray → Setup / Compatibility links USB registration, private LAN and existing owner-approved pairing. Each independent Host initializes its own UUID/SPKI/secrets. No developer endpoint is preselected.

Disconnect persists a paused state without deleting credentials; network/resume events do not reconnect it until explicit Reconnect. Change computer pauses the old Host and opens pairing; the new trusted QR determines the expected hostname/SPKI/server ID. Native DNS hints and HTTP caches are scoped to that intended ID, never the previous profile's identity. New approved credentials replace the active encrypted profile atomically. Only one Host is active; no simultaneous multi-Host feature is claimed. Returning to a previous replacement requires pairing again. UI preferences/layout caches remain scoped appropriately.

Forget/Unpair clears local Keystore-backed credentials. If the paused/offline old Host cannot confirm revocation, explicitly revoke on that Windows Host in Trusted Devices. Do not send its token to another endpoint. Signed APK updates with matching identity preserve pairing; unsigned artifacts are not installable releases. See INSTALLATION.md and RELEASE_GUIDE.md.

Protocol-v2 security requirements below remain authoritative: discovery never grants trust, Controller permissions never grant owner administration, and no token is issued before matching explicit Windows approval.

---

# Device pairing and trust (protocol v2)

Phase 9.2 changes the previous invitation exchange. Old permanent controller tokens require secure re-pairing. Pairing is closed at every process start; environment pairing codes no longer open it. This security change requires an independent re-audit before release.

## First use

1. Run production setup as the logged-in Windows user. Each data directory receives its own server UUID, RSA private key, internal Agent credential, DPAPI-protected owner credential and empty device registry. Keep that private directory separate from installed binaries.
2. Start DEVDECK. In the tray choose **Register USB Phone**, explicitly select the physical phone and approve registration. Unlock Android and authorize USB debugging. Registration is independent of application pairing.
3. Optionally choose **Private LAN / USB Only**, select an available Windows PRIVATE adapter and enable it. No source, properties or fixed LAN IP editing is needed. Firewall changes remain explicit.
4. On Windows choose **Pair Android Device**. On Android open Connection, choose **Scan Windows QR**, select USB or Wi-Fi and request a permission profile. The default is MONITOR_ONLY.
5. Android validates the QR and performs TLS verification before sending its one-time secret. Compare the displayed verification value with the Windows request, select the granted permission profile, then explicitly Approve or Reject on Windows. A request alone never receives a controller credential.
6. After approval, Android claims its credentials once and stores them using the existing Keystore AES-GCM storage. Both transports retain the same trusted Host and device identity.

The secure manual alternative is transferring the full short-lived payload from the trusted Windows pairing window. Manual IP/hostname entry and DNS-SD are discovery hints, never trust anchors. There is no six-digit PIN pairing protocol. Camera permission is used only for scanning; the scanner operates offline.

## Protocol

`POST /api/v1/local/pairing/open` requires the separate Windows owner credential, the exact management HTTP listener, both loopback addresses and no Origin header. The QR contains exactly: version (2), sessionId, pairingCode, expiresAt, serverId, serverName, hostname, certificateSha256, usbPort, wifiPort and wifiAddress. The secret has 256 random bits and expires after 120 seconds. No private key or long-term credential appears in it. One invitation and one pending request exist per Host. Opening another invitation cancels the previous one.

Android limits decoded UTF-8 payloads to 8 KiB, validates fields/version/ports/private endpoint hints/expiry and derives the expected logical hostname from the UUID. Pairing and refresh JSON bodies are never placed in URLs. All backend API writes have a 64 KiB body limit, including chunked bodies. Session, begin/claim and refresh budgets are bounded; the current shared per-address budget is 80 requests per 120 seconds, with at most 2,048 address entries. NAT/USB peers can share a budget; retry after expiry instead of bypassing it.

`POST /api/v1/pairing/exchange` atomically consumes the secret and returns a temporary request ID, polling ticket and shared verification value. It issues no device credential. Android polls `POST /api/v1/pairing/claim` at two-second intervals until rejection, expiry or approval. Only the separately authenticated owner decision permits a single claim. Sessions are in memory; restart invalidates them, including previously approved but unclaimed requests. A lost successful claim response requires starting a new owner-approved session.

The owner window shows device name, request time, requested profile and comparison value. FULL_CONTROL controllers cannot list/revoke other controllers, change permission profiles, open invitations or approve requests. ADB Reverse access to loopback does not confer owner authority.

## TLS identity and renewal

The stable logical identity is `devdeck-<UUID without hyphens>.local`, included as a DNS SAN; USB also uses the loopback IP SAN. The QR field `certificateSha256` uses the explicit `SPKI:<64 uppercase hex digits>` scheme for SHA-256 of the SubjectPublicKeyInfo. Existing leaf certificate pins remain understood for migration, but v2 provisioning requires SPKI.

Android uses the provisioned pin, certificate validity/server EKU checks and OkHttp's unchanged hostname verifier. A matching self-reported UUID is insufficient. Wi-Fi uses the stable hostname in the URL while native DNS routes it to a private endpoint candidate through the Android Wi-Fi Network socket factory. This preserves hostname checks across DHCP changes. DNS-SD can alter only endpoint hints; it cannot replace a saved pin, logical hostname or server identity. Discovery spoofing can cause unavailability; it cannot establish trusted TLS by copying an advertisement.

`setup.ps1 -Production -RenewCertificate` reuses the existing private RSA key and adds/retains the stable SAN. SPKI-paired clients retain trust through normal renewal. Legacy leaf-pinned clients must re-pair. Losing or corrupting an existing UUID, protected secret file or private key fails closed; restore a consistent backup. Replacing an installation identity is an explicit reset requiring secure re-verification of all controllers. Do not silently recreate individual identity files. Backup access is equivalent to Host identity access.

## Credentials and permissions

Opaque access tokens have 256 bits of randomness, a five-minute lifetime and in-memory verification hashes. Refresh tokens have 256 bits, a 30-day idle expiry and rotate on every successful renewal. Only hashes of refresh credentials persist. Backend restart drops access grants; a valid refresh restores access. One native authentication lock serializes renewals. At most one current access token per device exists. The registry is bounded to 64 devices; revoke unused devices from Windows.

A connection failure before refresh request headers are dispatched can reconnect normally. An ambiguous dispatched refresh failure marks renewal uncertain in encrypted storage; secure re-pairing is required instead of replaying the old refresh. This deliberately trades availability for a simple rotation protocol. Do not repeatedly retry a failed side-effect command; existing device/operation-scoped idempotency and unknown-outcome checks remain authoritative.

| Profile | Granted API scope |
| --- | --- |
| MONITOR_ONLY | System info/metrics/capabilities/SSE, authenticated connection status/harmless acknowledgement, read-only dashboard layout |
| BASIC_CONTROL | Monitoring plus master/session audio, mute, microphone mute, display brightness, media keys and own command acknowledgement status |
| FULL_CONTROL | Basic controls plus existing approved apps, macros, workspaces, managed processes, performance profiles, dashboard saves and diagnostics |

FULL_CONTROL never grants owner administration, unrestricted executable registration, arbitrary shell execution or private-key access. Hardware availability and permission must both permit an action. Native UI controls fail closed for unknown permissions. Production browser access is separately issued by an owner action, lasts five minutes, is not renewable and is accepted only on the normal loopback HTTP listener. Development static credentials remain loopback-only; production startup does not provision them.

Changing permissions invalidates active access grants and streams; the next native refresh receives the new profile. Revocation removes refresh verification material, access grants and active streams for that device across both routes. Pending macros are cancelled; running macros stop before subsequent action dispatch. A command or frame already dispatched cannot be recalled or reported as undone. Process-wide registry locks are released before slow stream cleanup.

## Forgetting and troubleshooting

Android Unpair clears only DEVDECK's paired configuration and key. It attempts a fresh authenticated self-revocation; an offline/401 response is not reported as confirmed revocation. If confirmation is unavailable, revoke the device from Windows Trusted Devices. Instrumentation uses separate test preferences/aliases and must not erase real pairing.

If QR pairing expires, check both device clocks and open a fresh session. For TLS failure compare the local Host identity and restore a consistent identity backup; never disable verification. For unreachable LAN check the selected adapter's Windows PRIVATE profile, explicit firewall rules, Wi-Fi client isolation and multicast availability. Manual address entry remains available when multicast is blocked. USB tunnel readiness alone is neither backend readiness nor device authentication, and exact physical attribution of a reverse-tunnel HTTP client is unavailable.
