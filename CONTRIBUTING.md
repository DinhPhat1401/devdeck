# Contributing

Phase11 release work uses config/release.json and check-release-version.ps1. Update all component versions together; Android code must increase, applicationId/signing identity stay stable. Run release.tests.ps1 and verify-release.ps1 for version/integrity guards plus the full documented build. Keep product remediation separate and tested; do not waive RA-101 findings or remove failing physical evidence. Pull-request CI has read-only repository permissions; no signing secrets or publication. Project license remains owner-pending, so clarify contribution/reuse terms before accepting broad external contributions. No generated candidates, private profiles, keys or raw logs in Git.

Read AGENTS.md, docs/ARCHITECTURE.md, docs/SECURITY.md and docs/DEVELOPMENT_SETUP.md. Preserve controller/service/provider boundaries, the central transport manager and shared samplers. Keep pinned dependencies compatible with Java21/Spring3.5.x, .NET10 and strict TypeScript.

Use focused reviewable changes and meaningful regression tests. Run affected backend, Agent/tray, frontend, script and Android checks. Record actual results; provider mocks cannot certify physical hardware. Unsupported metrics remain null with a status. Do not add arbitrary remote shell/path/argument execution.

Never commit runtime profiles, tokens, provisioning payloads, TLS/private keys, signing material, personal serials, raw diagnostics or personal application definitions. Use sanitized examples and isolated authorized-device tests that retain real app data. No automatic firewall/startup changes, third-party installations, ADB selection, history rewrite or publication.

Report vulnerabilities privately as described in SECURITY.md. Preserve dependency license/notices/source obligations. The owner has not selected a project source license; no contributor agreement or broad inbound grant is implied. Resolve licensing with the owner before accepting or distributing contributions.
