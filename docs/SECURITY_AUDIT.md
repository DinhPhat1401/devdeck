# Phase 9 security audit

> This is the historical Phase9 assessment. Current scoped fixes and regression evidence are in [REMEDIATION_REPORT.md](REMEDIATION_REPORT.md) and the Phase9.1 update below.

Date: 2026-12-03. Baseline and method: [AUDIT_INVENTORY](AUDIT_INVENTORY.md). Findings: [AUDIT_REPORT](AUDIT_REPORT.md). This is a bounded source/configuration/test review, not an exhaustive penetration test. No production security settings, credentials, device pairings, firewall rules or startup tasks were changed.

## Threat model and boundaries

| Asset/boundary | Attacker or failure | Reviewed protection | Evidence/remaining verification |
| --- | --- | --- | --- |
| Android credential and server identity | stolen phone, malicious LAN endpoint, discovery spoofing | Keystore AES-GCM private storage; explicitly provisioned identity/fingerprint; hostname validation and pinning; no release remote server.url | Kotlin DevDeckConnectionPlugin and Capacitor config inspected; native attacks/lifecycle not physically tested |
| USB trust | wrong handset, wireless ADB, charge-only cable, spoofed transport header | selected physical serial, Agent-owned reverse verification, authenticated loopback identity, no automatic selection | Agent parser and route-logic tests PASS; one authorized ADB handset inventoried; no tunnel mutation |
| LAN control API | unpaired LAN user, replay, credential theft | explicit private-address TLS listener; stable paired server; hashed bearer tokens, revocation, request budgets | Spring security/connection tests PASS; live LAN/certificate/renewal not tested |
| Browser-to-backend | hostile origin, XSS, CSRF | memory-only bearer session, omitted cookies, restricted CORS/origins and Sec-Fetch-Site handling; React text rendering | filters/API client/source inspected; no DOM HTML injection found in reviewed feature rendering; no complete XSS penetration test |
| Spring-to-Agent | unauthorized local process | independent bearer token, loopback bind, bounded HTTP timeouts | Agent HTTP/security tests PASS; not protection against a fully compromised same-user account |
| Local operator APIs | malicious network user, privilege confusion | local address/port/origin plus separate operator secret in LocalOperationsController, despite filter permit rules | source-reviewed; never equate permitAll in the outer filter with unconditional operator access |
| Application/process launch | hostile authenticated client, malicious imported macro | local ID allowlists, predefined arguments, no API shell input; process PID/start-time identity; health URLs limited to loopback | registry/macro/validation/ownership rejection tests PASS; actual process-tree kill/restart matrix NOT RUN |
| Persisted config/layout | malicious import, concurrent update, corrupt file | DTO/schema validation, revision checks, atomic file replacement | layout and repository tests PASS; no universal assertion that every corruption path is covered |
| Logs/diagnostics/package | credential leak, malicious support archive | allowlisted diagnostic export, redaction intent, bounded retention; runtime secrets outside package, DPAPI at Windows user scope | scripts inspected, limited scan below; exported real private runtime archive not generated |

Trust does not originate from charging, Wi-Fi association, discovery or an unverified transport label. Native Wi-Fi uses Android's Wi-Fi network socket/DNS routing. The leaf pin is intentionally provisioned trust, not a generic trust-all manager; hostname and validity checks remain necessary. Certificate renewal currently requires trusted reprovisioning/re-pairing, not silent acceptance of a new fingerprint.

## Confirmed issues

- **AUD-008 (High)**: vulnerable `tar` 7.5.24 in the build dependency graph. npm reported one affected High package, not a proven exploit of the shipped control API. Example advisory: [GHSA-mhqm-9wj8-w7r4](https://github.com/advisories/GHSA-mhqm-9wj8-w7r4), CVE-2026-140244. Full advisory set and ranges are retained in the scan response; affected-package presence is confirmed, DEVDECK exploitability is not demonstrated.
- **AUD-005 (Medium)**: credential revocation rejects new requests but has no direct hook to close existing telemetry streams. Potential disclosure lasts until the current stream disconnects/times out (configured 120 seconds); source-confirmed, timing not exercised against a real pairing.
- **AUD-003/AUD-004**: command safety issues are described separately in the main report. No evidence of automatically replayed duplicate macros was produced; do not upgrade a classification defect into an unsupported exactly-once claim.

No Critical vulnerability was confirmed. No unauthenticated remote shell, unrestricted client executable/argument API, backend-wide elevation or disabled hostname verification was found in the reviewed paths. Negative source findings do not constitute comprehensive security approval.

## Dependency checks actually run

| Ecosystem/command | Result | Limits |
| --- | --- | --- |
| `npm audit --json` after `npm ci` | **FAIL**, exit1; High1, Critical0, Moderate0, Low0; tar7.5.24, dev=true | build tooling risk; no exploit attempted |
| `npm audit --omit=dev --json` | **PASS**, exit0, zero reported vulnerabilities | corroborates build-only scope of the npm finding; does not clear Java/.NET/Android or compiled native dependencies |
| `dotnet list windows-agent/DevDeck.slnx package --vulnerable --include-transitive --format json` | **PASS**, exit0, no reported vulnerable packages | current NuGet feed result for Agent/tests, not proof of vulnerability absence |
| same command for `windows-agent/src/DevDeck.Tray/DevDeck.Tray.csproj` | **PASS**, exit0, no reported vulnerable packages | tray checked separately because it is not included by the Agent solution |
| `mvn org.owasp:dependency-check-maven:12.1.9:check -Dformat=JSON -DfailBuildOnCVSS=11 -DautoUpdate=false` in isolated backend | **BLOCKED**, exit1, `NoDataException`: local database absent | the high fail threshold only separates scanner availability from policy; **no Java vulnerability clearance** resulted; repeat with current authenticated database before release |
| Android Gradle dependency vulnerability scan | **NOT RUN** | no existing verified scan configuration; builds do not replace advisory scanning |
| SBOM/license/third-party redistribution review | **incomplete** | direct dependencies identified; no full transitive notices/license clearance; installer docs disclose Inno7.1.1 non-commercial compiler condition |

Full responses are under `audit/phase9/evidence/`. No dependencies were upgraded or lockfiles modified. Validate compatible fixes in Phase 9.1, including all advisory ranges; do not assume one suggested patch clears the full scan.

## Credentials, origins and exposure

Production uses loopback HTTP for the optional browser dashboard, independent loopback USB HTTPS, and opt-in private-address LAN HTTPS. Current default HTTP port is **10000**, Agent8765, USB TLS8444 and optional Wi-Fi8443. Agent and ADB must never be opened to the LAN. Existing user production configurations are not silently migrated by a changed default. The documented manual firewall rule must be scoped to the actual private address/profile/subnet/port; this audit did not modify or certify the host firewall.

Bearer APIs omit cookie credentials and use stateless authentication; blanket CSRF disabling is not by itself a cookie-CSRF defect in this design. Local operator controls need their additional local-origin/secret checks. Paired tokens are long-lived until revoked; the current credential model has no per-token expiry field. Expiring pairing invitations are distinct from expiring device tokens. Any requirement for expiring device tokens requires an explicit lifecycle policy and tests; do not claim such a policy already exists.

Limited source scan: **203** tracked/nonignored code/config files up to2MB, excluding documentation/audit text; no private-key headers, GitHub token patterns, AWS access-key patterns or credential-container filenames found. A further filename-only scan of those recognizable key/token patterns in the code/config paths across all **five accessible Git revisions** found no candidates. These checks are not an entropy scan, arbitrary token detector, complete historical/archive clearance or inspection of private user runtime stores. Therefore the accurate conclusion is **no confirmed secret found in the scanned subset**, not “repository/history/artifacts guaranteed secret-free.” Existing and rebuilt package manifests/hash evidence were inspected; private runtime configuration is excluded by packaging design. A full release scan should inspect archive contents and history using an approved secret scanner without printing candidate values.

## Required security closure

Resolve AUD-008, close or explicitly approve the bounded revoked-stream window, test command ambiguity/generation safety, complete Java/Android scans and transitive notice review. Validate certificate mismatch/hostname/expiry/renewal, revoked credentials and unauthorized origins against an isolated signed release on the actual USB and Wi-Fi paths. No secret values or physical serials should enter test reports. See the [remediation plan](REMEDIATION_PLAN.md).

## Phase 9.1 remediation evidence — 2026-12-03

AUD-008 is resolved with a scoped tar8.0.5 override for pinned Capacitor CLI8.6.3. npm audit exits0 with zero reported vulnerabilities; separate solution/tray NuGet scans exit0 with none reported. Actual template extraction, cap sync and APK builds verify the major-version override's used API. Java/Android advisory completeness and license clearance remain open; unchanged dependencies do not convert an earlier blocked scan into PASS.

AUD-005 now closes principal-owned streams on durable revoke, serializes registration against revoke and fences queued delivery. The only completion authorization exception is a server-marked ASYNC dispatch of the previously authenticated GET/system/events; new requests and unmarked dispatches remain denied. MockMvc async/negative/race tests and a real isolated release HTTP test pass. Real TLS accepts the explicitly provisioned local certificate, rejects the untrusted chain, and keeps hostname validation; no TLS bypass, trust-store installation, LAN or firewall exposure was used. Three listeners were loopback-only.

Native release cleartext restrictions are retained. Fingerprint/URL/certificate/epoch JVM tests pass in debug and release; Android14 physical Keystore tests pass using unique test-only aliases/preferences. Production retryOnConnectionFailure is disabled for native HTTP to avoid implicit side-effect replay. No real phone credential was printed, revoked or reset. Broader pairing/routing/lifecycle and old-OS tests remain pending. See [Phase9.1 report](REMEDIATION_REPORT.md).
