# Native Windows Host UX — Phase11 continuation

Candidate1.10.0-rc.3, Android code14. NOT READY for public release. Earlier rc.2 binaries are preserved; no automatic install, signing, commit, push or publication.

## Scope

- Dedicated native Host Overview with service reachability, process state, cached USB/LAN status and trusted-client record count. Visible/active-only10-second refresh; no telemetry stream or hardware probe added. Minimized/deactivated/closed windows stop refresh.
- Open Host from Start Menu/Tray; double-click Tray focuses the native manager. A per-user local activation event opens only the existing window and carries no arguments/commands. Duplicate autostart remains quiet. Lifecycle operations reuse the existing supervisor and process ownership guards.
- Grouped Tray menu, shared dark native chrome, original seven-resolution icon in EXE/Tray/windows/installer, DPI scaling and keyboard accessibility. No browser engine or Electron.
- Setup groups preparation, connectivity and optional preferences. Busy actions block duplicate clicks and retain actual results. Existing explicit startup confirmation remains.
- Pairing uses a QR/verification split view, persistent permission/decision footer, clear unavailable/expired states and initially disabled approval. Read-only permissions remain default. No credential before Windows approval; opening preview never opens real pairing.
- USB/LAN require explicit selection, show unavailable states and provide refresh. No automatic phone or adapter selection, raw ADB mutation or firewall changes.
- Trusted clients show current profile on selection, lock mutations until a selection exists, offer refresh/empty/error guidance and default revocation confirmation to No.
- Approved apps use a library/editor split, clear labels, safe confirmation, disabled incomplete approval, bounded JSON input and server revision checks. Discovery remains a disabled suggestion; remote paths/commands remain forbidden.
- Local Browser Access presents the existing owner-issued session API through explicit Create and Copy actions. No credential in URLs, logs or files; no automatic renewal/retry. Clipboard is shared with other local apps/history and is explicitly disclosed. Android Settings routes to native pairing instead of asking for a browser token.

## Verification

Source native build PASS, zero warnings/errors; eight constructor/theme/safety contracts PASS. Initial controls for app approval, LAN enable, device mutations, pairing approval and browser-token copy are disabled. All product code remains on existing authenticated APIs.

Isolated Windows previews reviewed for Host Overview, application library/editor, pairing, local browser access, USB, private LAN and trusted-client unavailable states. Earlier overlapping previews obscured parts of screenshots; private layout instrumentation confirmed contained header/footer bounds, and the single-window pairing view was inspected again. Real approved QR/camera, all control interactions, Windows multi-DPI/high-contrast configurations and signed installer UI are not claimed verified.

Final frontend lint and39 unit tests PASS, including two native/browser Settings cases. A preliminary overly broad Capacitor mock was corrected before the final run. Full fresh candidate build and exact portable smoke completed successfully as recorded below. No failed required test is bypassed.

## Remaining gates

Physical installation/upgrade/uninstall/logon, activation with an already-running installed Host, real phone UI/pairing and transport switching, long stability, authorized signing and licensing remain open. Independent Spring advisory/maintenance review (RA-101-003) remains open. Native UI work does not waive release gates or prove hardware compatibility.


## Completed candidate verification (2026-12-03)

Full sanitized snapshot build PASS: backend59, Agent60, Tray9, frontend lint/Vitest39/Playwright24; Android12 JVM tests per debug/release variant, assembleDebug/assembleRelease and debug instrumentation APK assembly PASS. Strict TypeScript/production frontend, framework-dependent win-x64 Agent/Tray publish and Inno installer compile PASS. Four .NET lockfiles, npm direct locks and Gradle distribution SHA checked. Existing lifecycle,40 foreign-task guards, benchmark auth, notice evidence, independent identity, migration and safe-uninstall regressions PASS.

One earlier rc.3 attempt stopped at TypeScript's unused React import in the new test. That import was removed; no assertion/test was skipped. The final full pipeline passed. Native source build has zero warnings/errors; separate Agent tests retain Windows platform analyzer warnings and Gradle reports deprecation warnings. These warnings were not counted as failures or hidden.

Exact portable ZIP smoke PASS: authenticated health/web/TLS, anonymous rejection, local-only browser grant isolation, no Controller grant before owner approval, actual SSE and revoke/access/refresh rejection, restart, identity retention and owned shutdown. Eight form/theme/disabled-state/selection/QR/icon constructor contracts PASS against actual packaged Tray DLL SHA2560946a79d024bc88b291862141dd4dec2b1d4123d5ae5382ce2f8549917fc0ab6. This is not installer execution, browser-copy success testing or real Android/hardware verification.

Package pattern review:704 files, no configured pattern findings; limited review does not prove universal secret absence. No new signing identity/license was created. Manifest verifies com.devdeck.app, code14, minAPI24/target36, bundled assets, no remote server.url and release cleartext disabled. Debug test signer unchanged; unsigned release APK cannot be installed.

Baseline14f6c14be206ff930fd7d326c071f549ecd1228b plus exact source-manifest hashes; WORKING_TREE_SNAPSHOT, not a clean publication commit. Source snapshot .tools/phase11-source-c9e20388b0be45309eda4df42cc30fe3; private build log .tools/phase11-build-012d9fd1315d40c9a54a2aca5dce8eb3.log. No byte-for-byte reproducibility or new performance measurement claimed.

| Artifact (dist/release/1.10.0-rc.3/) | Bytes | Signing | SHA-256 |
|---|---:|---|---|
| DEVDECK-1.10.0-rc.3-debug.apk | 5842803 | VERIFIED_DEBUG_TEST_IDENTITY | `f48584f6195cd969f8c1a11be2e836874a7908b68b4ebea4491e6833075943a9` |
| DEVDECK-1.10.0-rc.3-release-unsigned.apk | 4566811 | UNSIGNED_NOT_INSTALLABLE | `d25aa3c047d7ed65231788ad5cb032c95c5bfa782723ceb3e2c5e49035115642` |
| DEVDECK-1.10.0-rc.3-windows.zip | 36648908 | NOT_APPLICABLE | `b865b4ac93e1f6ae6cdce9c5537a4eb2a512dfa7ed8a5c856720391871c0c021` |
| DEVDECK-Setup-v1.10.0-rc.3.exe | 36436866 | NotSigned | `680b7a586deaaa569e667f846317fde463f4642e9f27f1990c2d5e5701dbde67` |

Evidence: audit/phase11/host-ux/evidence/package-smoke.json and packaged-theme-contract.json. Generated release-manifest.json/SHA256SUMS.txt are authoritative for filenames/bytes. Reports updated after verification are distributed alongside binaries; embedded package documentation is frozen at pre-verification snapshot time. Binary bytes are unchanged by post-build report copies.

## Changed implementation paths in this UI checkpoint

- Native: windows-agent/src/DevDeck.Tray/{HostWindow,BrowserAccessWindow,DeckUi,DeckForm,Program,FirstRunWindow,PairingWindow,ConnectivityWindows}.cs; DevDeck.Tray.csproj; Assets/devdeck.ico.
- Frontend: src/main.tsx, src/polish.css, src/features/monitor/Resources.tsx, src/features/dashboard/DeviceRuntime.tsx, src/features/Settings.tsx, index.html; appearance/dashboard E2E and Settings unit tests.
- QA/build: audit/phase11/ui-preview/{Program,BrandAsset}.cs and project; package-smoke.ps1 accepts a separate evidence destination; release guard fixtures use configured version/code.
- Version alignment: config release/runtime manifests, backend POM, frontend package/lock, Android app Gradle, Windows Directory.Build.props and installer .iss (branding).
- Documentation: PROGRESS, UI_REFRESH_REPORT, WINDOWS_HOST_UX_REPORT, INSTALLATION, USER_GUIDE, QUICKSTART_VI, TEST_INSTALL_GUIDE_VI, README, CHANGELOG, RELEASE_NOTES, RELEASE_GUIDE, RELEASE_READINESS, RELEASE_BUILD_REPORT, THIRD_PARTY_NOTICES. Earlier dirty remediation work is preserved, not claimed as newly authored UI work.

Final release decision remains **NOT READY**. No actual installer/APK installation, Windows startup/firewall modification, real hardware write, commit/push/tag/upload/publication.
