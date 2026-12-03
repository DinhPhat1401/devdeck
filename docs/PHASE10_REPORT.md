# Phase 10 implementation and validation

Date: 2026-12-03. Baseline Phase9.2 `da74c37` was committed and pushed at the owner's request before Phase10. Phase10 is an uncommitted local candidate. No release, public-repository change, new signing identity, project license or automatic third-party installation is authorized or performed.

## Implemented boundaries

- Host and Controller remain independent local products using the existing Spring/Agent/tray/Capacitor architecture.
- Capability registry has six stable states over existing snapshots/observations. Zero stays real; missing readings stay null. Manufacturer detection gates optional G-Helper; general controls remain independent. Expensive detection is explicit, single-flight and throttled; registry GET does not re-query hardware.
- Native tray setup guides runtime checks, initialization, start/readiness, bounded capabilities, USB/LAN/pairing, optional explicit autostart and application approval. Generic templates apply only to new layouts. No mandatory terminal/source changes for ordinary use.
- Local app suggestions use known App Paths and narrow install locations. Approval is owner-only, fixed-definition, bounded, revision-checked and atomically persisted. Remote Controllers never receive executable paths/arguments or register definitions.
- Android opens setup when unpaired, persists explicit disconnect, supports replacement pairing and isolates native route hints/cache by intended Host. One active encrypted Host profile; previous Host selection requires pairing again. TLS hostname/SPKI and owner approval remain intact.
- Actual WebView baseline is checked separately from minSdk; API24 declaration does not certify old phones. ID stays com.devdeck.app; candidate versionCode11/name1.10.0-rc.
- Per-user private state remains separate from application files. Schema-v1 migration validates, backs up and atomically replaces only configuration while preserving identity and unknown fields. Installer candidate targets Windows11x64, optional shortcuts/startup, default data retention and explicit guarded default-profile deletion.
- Runtime prerequisites, clean-source packaging, notices, CycloneDX inventory, public-source review and user/developer documentation are added. Java/.NET/PowerShell/ADB/drivers/G-Helper are not bundled or auto-installed.

## Evidence scope

Backend/Agent/tray/frontend/Android/script results and exact candidate paths are recorded in audit/phase10/evidence/results.json after verification. Early sandbox-local HTTP/testhost failures are environment failures and are not silently counted as passing; completed normal-user runs outside that sandbox are the verification runs.

The authorized Xiaomi receives debug/test APKs with -r and isolated credentials/Keystore aliases. Six instrumentation tests cover storage integrity, replacement without credential merge, strict QR, real TLS/hostname and owner-approved protocol with rotation/revocation. Selected tunnel restoration after owned Agent restart is exercised. This is not a camera/human first-run GUI, real Wi-Fi network transition or second-PC certification. Actual new native UI and installer lifecycle require independent physical/VM validation.

Independent profiles verify UUID/SPKI separation, same-key renewal and private DACLs. Migration tests check backup, unchanged identity/private-state markers, preserved extensions, idempotence and unknown-version rejection. No real installed profile, startup task or firewall rule is altered. No disruptive hardware write/macro is used as a benchmark.

## Release blockers

Legitimate production APK/Windows signing, owner-selected source license, unresolved legacy Mono.Posix exact terms, embedded native/MPL/LGPL corresponding-source compliance, independent pairing/transport security review and full physical/clean-install matrix remain open. Candidate artifacts are for controlled evaluation, not public readiness. See COMPATIBILITY.md, TEST_MATRIX.md and RELEASE_READINESS.md. Phase10.1 is next; it is not implemented here.

The guarded data-removal script passed isolated workspace tests for explicit confirmation, active-lease rejection, reparse-point rejection before deletion and preservation of unrelated sibling data. This does not verify the real installer GUI or deletion of a real user profile.

## Verified software results

| Check | Actual result |
| --- | --- |
| Maven clean verify | PASS, 58 tests, no failures/errors/skips |
| Agent Release xUnit | PASS, 47 tests |
| Tray xUnit and actual win-x64 publish | PASS, 9 tests; WinForms candidate compiled |
| Frontend | ESLint, strict TypeScript and production build PASS; 37 Vitest tests |
| Browser E2E | PASS, 21 tests across 640×360, 800×360 and 360×640 |
| Android Gradle | Debug and release unit variants: 12 tests each (11 behavior checks plus one retained template arithmetic test); assembleDebug, test APK and assembleRelease PASS |
| Authorized physical phone | Six instrumentation tests per independent Host fixture, both PASS with identical debug APK and retained real data; not twelve unique tests |
| PowerShell | Lifecycle mocks, independent identity/renewal/DACL, migration and isolated guarded uninstall suites PASS; script parser PASS |
| Packaged lifecycle | Start/restart/stop, selected USB restoration, actual TLS, approval, SSE/revocation and Spring-served browser assets PASS |
| Installer | Inno7.1.1 compilation PASS; not executed as a real install/uninstall |
| Distribution review | 549 resolved components, 229 content-addressed package license/notice texts plus pinned upstream notices; one unresolved legacy license declaration; public clearance still blocked |

Phone evidence: Android14/API34, WebView158.0.8127.46, arm64-v8a/armeabi-v7a/armeabi reported by that phone. Release APK contains no JNI .so entries, declares min24/target36, bundles dashboard/notices/SBOM and has no server.url or production cleartext permission. This is not physical validation of every listed ABI/Android version. Debug signature is verified and matches Phase9.2; no legitimate release signing identity was supplied.

## Candidate artifact paths

- dist/phase10/DEVDECK-Setup-v1.10.0-rc.exe — unsigned Windows11x64 evaluation installer.
- dist/phase10/DEVDECK-1.10.0-rc-windows.zip — framework-dependent Host bundle with external runtime requirements.
- dist/phase10/DEVDECK-1.10.0-rc-debug.apk — signed by the existing debug identity, authorized tests only.
- dist/phase10/DEVDECK-1.10.0-rc-release-unsigned.apk — unsigned, NOT directly installable as a production APK.
- dist/phase10/runtime-dependencies.json, THIRD_PARTY_NOTICES.md, SBOM.cdx.json, CHANGELOG.md and SHA256SUMS.txt.

Exact hashes/signing facts and limits are in ../audit/phase10/evidence/results.json. The extracted private build snapshot remains under ignored .tools; package contents contain no private runtime profiles. Source-equivalence evidence checks the compiled product inputs against the final source. Created/modified paths are listed in ../audit/phase10/evidence/changed-files.json. No Phase10 commit/push/upload/publication was performed.
