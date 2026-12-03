# Phase 10 distribution security scope

Root SECURITY.md defines private reporting. Public release is blocked pending independent security/legal/signing/physical validation. No project license/signing identity is silently created. Clean-source packaging excludes private profiles, ADB selections, credentials, keys and environment/SDK configuration. Runtime identities remain unique/private per installation.

New setup/application endpoints require the existing separately authenticated loopback owner boundary; FULL_CONTROL and browser Origins cannot administer it. Application approval uses bounded fixed definitions and atomic revision checks. Native replacement uses the new Host's expected identity for route hints/cache, preserving TLS hostname and provisioned SPKI validation. Disconnect stops reconnection and invalidates in-flight probes/commands.

History review found a historical personal-directory documentation example, not a confirmed credential by the limited scanner. Current text is sanitized; old Git exposure remains. No automatic history rewrite/force-push or unsupported claim of secret absence. See ../audit/phase10/README.md and RELEASE_READINESS.md.

---

# Security

## Phase 9.2 security model supersedes legacy pairing

Read [THREAT_MODEL.md](THREAT_MODEL.md) and [PAIRING.md](PAIRING.md). Owner-approved QR provisioning, SPKI TLS identity, expiring opaque access and rotating refresh credentials replace immediate permanent token issuance. Permission profiles are enforced at the backend; controller credentials never authorize owner administration. Production controller APIs require TLS. Browser access is a short-lived, non-renewable loopback grant issued by the owner. Paired credentials remain native-only in Keystore storage.

Private Windows configuration is DPAPI protected where applicable and ACL restricted to the interactive user and SYSTEM. Installation artifacts contain templates, not runtime identity. No firewall/startup changes occur without an explicit setup action. Compromise of the Windows account or an approved controller remains a residual risk; see the threat model. Substantial protocol changes require independent re-audit before release.


## Listener boundaries

The normal Spring development API, Vite development server and Windows Agent bind to IPv4 loopback by default: ports 8080, 5173 and 8765. The Agent rejects non-Windows, non-interactive and session-0 startup. It always binds its single Kestrel listener to `127.0.0.1`; it is never exposed directly to Wi-Fi.

Network access is opt-in through `DEVDECK_NETWORK_ENABLED=true`. Spring then adds TLS-only connectors on an explicitly assigned host interface: the configured private LAN address on port 8443 and loopback `127.0.0.1:8444`. The Java configuration rejects loopback/wildcard/public addresses, invalid/equal ports and missing keystore configuration. Use Windows Firewall to allow the HTTPS LAN port only on the private network profile and trusted local subnet. Do not port-forward or expose it to the Internet. Disable the feature again by unsetting the opt-in variable.

## Device pairing and credentials

`scripts/dev.ps1` creates separate random, session-only browser and Agent bearer tokens and a 24-byte one-time Android pairing code. The pairing code is displayed in the interactive console, expires ten minutes after the development session starts, is single-use, and is rate-limited by client address. Do not paste it into logs, screenshots or chat. Spring stores only a SHA-256 digest of each issued pairing code and its absolute expiry in the atomically replaced local pairing-state file, so restart cannot revive a consumed code. The pairing endpoint returns a random 256-bit device token once; the server persists only its SHA-256 digest. Paired devices can revoke their own credential or another listed paired credential through authenticated endpoints. Android unpair attempts server revocation over its verified routes before deleting the local credential; if offline it reports that server revocation was not confirmed.

Browser tokens exist only in in-memory Zustand state and are cleared on disconnect or reload. The Android plugin stores the server ID, approved URLs, preference, device ID, certificate fingerprint and token as AES-GCM ciphertext in private app preferences under an Android Keystore key. Pairing data and tokens never enter JavaScript storage. Unpair deletes the ciphertext and its Keystore key.

The legacy `DEVDECK_DEVICE_TOKEN` environment variable is supported for manual browser/API testing. Use a randomly generated value of at least 32 characters; rotate it by restarting without that credential. Never place real secrets in source, command history or committed environment files.

## TLS identity and cleartext

Release Android networking requires HTTPS. The server presents a PKCS#12 certificate whose SANs include the exact Wi-Fi host name/IP and `127.0.0.1` for the USB loopback URL. Provision the SHA-256 certificate fingerprint through a trusted local channel; `scripts/get-cert-fingerprint.ps1` reads the public certificate from a protected PKCS#12 keystore without printing its private key. The native OkHttp client pins the leaf certificate digest and retains normal hostname verification. It rejects redirects. A certificate renewal or identity/address change requires fingerprint re-verification and device re-pairing.

Only the debug APK permits HTTP to `127.0.0.1` or `localhost`, with an Android network security configuration limited to those names. The main and release manifests disable cleartext. WebView mixed-content protections remain enabled. Never use a trust-all manager, disable hostname verification, or configure a remote Capacitor `server.url`.

## Request and command protections

Pairing device APIs, system APIs, hardware controls, connection diagnostics, SSE and command status require a bearer device credential. The one-time code is the sole public pairing exchange. The stateless API uses bearer headers rather than cookies; the rest of Spring's default security chain retains CSRF protections. CORS is restricted to the two local Vite development origins.

Command IDs are scoped by device and operation and bind to a SHA-256 payload digest. Launch/media duplicates with the same payload return the saved outcome; a changed payload returns 409. IDs are bounded to 500 records and retained for 30 minutes. Side effects are not automatically retried after a timeout or ambiguous transport failure. Status remains `unknown` when the record was lost after restart or expiry.

ADB setup asks the operator to choose one authorized physical USB device. The selected serial is private to the interactive Windows user's local application data. Public responses expose only state and port values. ADB calls use `ProcessStartInfo.ArgumentList`, fixed arguments, a bounded three-second timeout and the explicitly selected serial. DEVDECK never enables wireless debugging, chooses a device silently or runs arbitrary commands. USB is considered connected only after the backend bearer request, paired server ID and Agent tunnel state all pass.

Wi-Fi requests use the Android Wi-Fi network's socket factory and DNS. Cellular is not a fallback. The Android process is never globally bound to Wi-Fi, preserving loopback USB. Local Wi-Fi does not require Internet validation. Network discovery and unrestricted scans are not used.

## Hardware safety

Run under a regular user account. GPU polling remains opt-in to avoid waking a discrete GPU; motherboard/EC polling remains opt-in at current privilege only. No backend elevation, EC register writes, custom fan curves, undervolting or overclocking are present. Actual sensor and actuator support is capability-detected. Review the brightness floor before writes and physically verify behavior before enabling controls for a new display or audio path.

## Macro and process boundaries

Macro steps accept only typed parameters and approved IDs for executable, URL and process targets. Process definitions and profile catalogs are editable on the PC. Process stop requires a verified live process started by this backend. Execution and cancellation history is scoped to the initiating credential. Keep macro state and process ownership files in the operator account's private data directory. See [MACROS.md](MACROS.md).

## Production release

Production pairing invitations require a local operator credential. Device mutations and reads have separate authenticated rate limits. Production USB and Wi-Fi validate pinned TLS identity. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

Monitor configuration is available only on the local operator API. The Agent sampling lease uses the existing loopback bearer. The installer is scoped to the interactive user. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).
