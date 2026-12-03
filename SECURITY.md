# Security policy

This candidate is not approved for public production use. See docs/RELEASE_READINESS.md for open gates; older phase artifacts are historical evidence.

Contact the repository owner privately through an existing trusted channel, or GitHub private vulnerability reporting if the owner enables it. No unverified email or response SLA is advertised. If no private route is available, request one without posting vulnerability details publicly. Supply affected version, isolated reproduction and sanitized impact. Never publish live tokens, QR payloads, phone serials, keys or private logs.

Owner management is separately authenticated on loopback. FULL_CONTROL never grants administration. Pairing is short-lived, single-use, rate-limited and requires explicit matching Windows approval. Revocable rotating device credentials are encrypted in Android Keystore. Provisioned SPKI trust and the stable logical hostname must both match; discovery never grants trust.

Wi-Fi is opt-in on an approved private adapter over TLS. Private LANs are not inherently trusted. USB debugging grants substantial computer access: authorize only your own computer and revoke unused authorizations. A reverse mapping cannot attribute the exact physical HTTP client. Agent and ADB management remain local. Never disable TLS/hostname verification or Windows Firewall; no Internet remote control is supported.

Only the Windows owner approves executable paths and fixed arguments. Controllers use approved identifiers. Imported layouts/macros are bounded validated data, not executable code. Transport changes suspend commands and do not replay ambiguous effects.

See docs/PAIRING.md, docs/THREAT_MODEL.md, docs/SECURITY.md and audit/phase10/README.md. Pattern-based Git review is not proof of absence; no automatic history rewrite or force-push is performed.
