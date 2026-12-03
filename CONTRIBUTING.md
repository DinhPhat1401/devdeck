# Contributing

Read AGENTS.md, docs/ARCHITECTURE.md, docs/SECURITY.md and docs/DEVELOPMENT_SETUP.md. Preserve controller/service/provider boundaries, the central transport manager and shared samplers. Keep pinned dependencies compatible with Java21/Spring3.5.x, .NET10 and strict TypeScript.

Use focused reviewable changes and meaningful regression tests. Run affected backend, Agent/tray, frontend, script and Android checks. Record actual results; provider mocks cannot certify physical hardware. Unsupported metrics remain null with a status. Do not add arbitrary remote shell/path/argument execution.

Never commit runtime profiles, tokens, provisioning payloads, TLS/private keys, signing material, personal serials, raw diagnostics or personal application definitions. Use sanitized examples and isolated authorized-device tests that retain real app data. No automatic firewall/startup changes, third-party installations, ADB selection, history rewrite or publication.

Report vulnerabilities privately as described in SECURITY.md. Preserve dependency license/notices/source obligations. The owner has not selected a project source license; no contributor agreement or broad inbound grant is implied. Resolve licensing with the owner before accepting or distributing contributions.
