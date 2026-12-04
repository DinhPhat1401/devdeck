# English / Vietnamese UI — Phase11 maintenance

Candidate1.10.0-rc.4 / Android code15. No next product phase, publication or real installation. Existing rc.3/rc.2 and the owner's rc.1 backup are retained. Public release remains NOT READY for the previously documented security, physical, signing and license gates.

## Implemented scope

Shared bundled English-fallback/Vietnamese catalog; dashboard navigation/pages/forms/status/accessibility; language choice available before Android pairing; Windows Host/Setup/Tray selectors and native management surfaces. Live change preserves component state, user labels, input values, command identifiers and credentials. Language is a local nonsecret preference; Android credentials remain in Keystore.

Technical terminology, hardware names/readings, raw diagnostics and protocol values remain unchanged. Platform/system dialogs follow OS language. Windows saves atomically and reports a session-only selection if persistence fails. Existing transport/authentication/hardware APIs and polling cadence are unchanged.

## Verification before candidate packaging

Frontend lint,43 unit tests and27 E2E across640×360,800×360,360×640 PASS. E2E covers all routes in Vietnamese, reload persistence, unchanged unsent input/custom names, zero command writes while changing language and return to English. Additional unit regression preserves one pending slider command without replay. Native locale assertion count and exact-artifact results are recorded after the final build.

Catalog/static-key coverage and a real Vite dev-server check PASS: shared catalog served, unrelated harmless `.tools` fixture denied, owned dev listener closed. No private content is read for that test. Source native build/eight-form constructor safety checks PASS. Isolated Vietnamese Host preview reviewed for font rendering/layout; two missed navigation labels and one long label were corrected afterward. No real pairing, browser-token copying, hardware writes, startup/firewall changes or APK/installer installation.

## Final candidate verification — 2026-12-04

The full sanitized-source pipeline completed without skipped/reused tests. Backend59, Agent60, Tray9, frontend43 unit tests and27 Playwright tests PASS. Android debug/release JVM variants each passed12 tests with zero failures/errors; debug/release/instrumentation APK assembly, frontend lint/strict TypeScript/production build and Inno installer compilation PASS. Private log: `.tools/phase11-build-8b0ed2b7dc6140999be46f3057f38935.log`.

Exact rc.4 ZIP checksum verification, loopback backend/Agent health, bundled web assets, TLS authentication, local browser-grant boundary, pending pairing before owner approval, SSE/revocation, restart, independent profile identity retention and owned shutdown PASS. No installer or APK was installed. Evidence: `audit/phase11/localization/evidence/package-smoke.json`.

The Tray DLL extracted from that exact ZIP passed18 locale assertions and eight form constructor/security contracts using isolated fixtures. Evidence: `packaged-localization.json`, `packaged-forms.json`, `packaged-dll.json` in the same directory. Checks include unchanged secret input/role/enabled state and technical identifiers, live captions/accessibility, atomic preference restoration and persistence failure. Source/catalog check:646 entries and392 static UI keys PASS. The isolated visual preview was closed; smoke-owned listeners were shut down. Real Host/user data and other processes were not changed.

All files below are under `dist/release/1.10.0-rc.4/`:

| Artifact | Bytes | SHA-256 | Signing |
| --- | ---: | --- | --- |
| DEVDECK-Setup-v1.10.0-rc.4.exe | 36462204 | 8aa1b116edee934697c9997039a4bd41bb16533b8e43d331d1388ea6899942e2 | Unsigned |
| DEVDECK-1.10.0-rc.4-debug.apk | 5863047 | 8af2e432eb9b677e86deb7ca72f764c2392026d7a2edb3012f3a3b11b69f7e4f | Verified debug/test identity |
| DEVDECK-1.10.0-rc.4-release-unsigned.apk | 4583927 | 68d5261ba9d8fc9f1c49ed5827d1a642251c508fda84894b4249999b1d727cdf | Unsigned; not installable |
| DEVDECK-1.10.0-rc.4-windows.zip | 36703095 | c987c9d418d77ad2cce979b5115a8529478af665ce2b6f385058fda3fdd5c402 | Not applicable |

Build provenance is a dirty working-tree snapshot over baseline14f6c14be206ff930fd7d326c071f549ecd1228b, not a clean committed revision. The sanitized1125-file snapshot manifest SHA-256 is26e4941308b8ead93eab3ee17309098782d25e010aa7368233b4e9572fa71b17. Post-build report/evidence additions do not change the four binaries; SHA256SUMS/release metadata are re-finalized afterward. No byte-for-byte reproducibility is claimed.

Changed localization implementation: shared catalog; React i18n/store/selector, page/component UI copy and document language; Windows UiLanguage, DeckForm, Host/Setup/Tray integration and dialog wrappers; Vite shared-catalog allowlist; unit/E2E/native QA fixtures. Release version configuration, documentation and ignore rules were updated. Existing unrelated Phase11 changes remain intact. No backend API or hardware-provider behavior was changed for localization.

## Remaining verification

Physical Android language/reload/update, actual installed Tray language switching, multiple Windows DPI/high-contrast configurations and platform dialogs remain unverified. Existing independent Spring maintenance review, signing and licensing blockers remain open. The inherited manifest gate concerning replacement packaging is satisfied for this software candidate by the results above; clean installation and physical transport gates are still open. No measured performance improvement or public readiness is claimed.
