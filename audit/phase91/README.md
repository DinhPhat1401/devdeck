# Phase 9.1 regression evidence

Baseline: b9487d76cef35c43a0340110791be5c0d8309c12. The repository was clean before remediation; no new commit/push was made. See [the remediation report](../../docs/REMEDIATION_REPORT.md) for finding scope and remaining gates. Original Phase9 evidence in ../phase9 was not changed.

## Executed commands

- A fresh source copy in P:/DevDeck/.tools/phase91-release ran scripts/build.ps1 without ReuseVerifiedBuild. Local .NET10 SDK was prepended to PATH; Maven used forkCount0 and the existing Mockito startup javaagent. NuGet restore audit was separated from the explicit current advisory queries below.
- The full backend clean verify was repeated after the real terminal-SSE-dispatch defect was fixed, including a slow-cleanup authentication isolation regression:45 tests passed. The rebuilt JAR then passed a real isolated HTTP/TLS/SSE/revoke test. Its SHA256 matches the final package JAR.
- Frontend: npm ci, npm run lint, npm test, npm run e2e -- --workers=1; E2E invokes strict TypeScript/production Vite build.32 unit/DOM/tooling tests and18 responsive browser tests passed.
- .NET: dotnet test windows-agent/DevDeck.slnx -c Release --artifacts-path ... -m:1;20 Agent and5 tray tests passed; Agent/tray Release publish succeeded. The new tray test project links the same pure runtime-state source used by the actual tray, without starting WinForms or controlling hardware.
- Android: cap sync android; gradlew testDebugUnitTest :app:testReleaseUnitTest assembleDebug :app:assembleDebugAndroidTest assembleRelease --no-daemon --console=plain.8 application host tests passed per variant (7 substantive native tests plus retained arithmetic scaffold).
- The operator explicitly selected Xiaomi2109119DG. adb -s selectedPhysicalDevice install -r/-t and am instrument ran the3 tests against the final APK; IDs/Keystore/tamper checks passed. No serial is retained in this evidence. The first restricted install was retried only after operator unlock/approval. No uninstall or pairing/data reset was used.
- Task Scheduler actions were mocked by scripts/tests/lifecycle.tests.ps1 in an owned temporary workspace; no actual startup task was installed. PowerShell syntax and noninteractive background heartbeat contracts passed.
- npm audit --json returned0/zero issues; dotnet list ... package --vulnerable --include-transitive --format json returned0/no reported vulnerable packages for solution and tray. Java/Android complete advisory review remains incomplete.
- After final backend tests/runtime smoke, scripts/build.ps1 -ReuseVerifiedBuild -SkipAndroid refreshed packaging from the verified unchanged other components and current JAR/docs. Inno7.1.1 compiled the installer without running it. This was packaging reuse, not a claim to rerun every suite after a backend-only fix.

## Evidence index

- production-build.txt: full initial production pipeline output, including44 Java,20 Agent,5 tray,32 Vitest,18 Playwright and Android tasks.
- backend-final.txt: full45-test clean verify after the terminal ASYNC completion correction.
- phone-final.txt: final installed APK instrumentation3/3 and single cold launch1629ms.
- phone-install-first.txt: initial Android INSTALL_FAILED_USER_RESTRICTED before operator approval.
- android-first-instrumentation-build.txt: unqualified assembly pulled incompatible third-party Cordova sample instrumentation dependencies; retained as failure evidence. The corrected product task is :app:assembleDebugAndroidTest, not a weakened assertion.
- android-regression.txt: successful targeted product instrumentation/debug/release build and unit suites.
- npm-audit.json, tar-tree.json, nuget-solution.json, nuget-tray.json: actual final advisory responses/dependency path.
- runtime-smoke.json: all9 actual isolated release checks passed; trusted CA/hostname verification retained, untrusted TLS rejected, clean SSE revocation and new401, three loopback-only listeners. Test pairing belonged only to the disposable profile. The initial response-committed completion failure is documented in the report and was fixed before this passing result.
- benchmark-summary.json: sanitized before/after numeric observations with exact scope/sample limits; no real phone serial, token, hostname or process-ID list. benchmark-after-jar-sha256.txt identifies the earlier post-primary-fix benchmark JAR before the final SSE completion correction. No-SSE sampling does not exercise that later correction.
- artifacts.json: final absolute paths, hashes,117-entry manifest/zero mismatches, exact runtime-tested JAR match, exact physically installed debug-APK match, Windows NotSigned and APK signature checks.
- test-summary.json, changed-files.json, source-pattern-scan.json: scoped result/source inventories and a limited224-file key/token pattern scan, zero candidates; not full history/archive secret clearance.
- phase91-debug-signature.txt / phase91-release-signature.txt: debug verifies with v2; release fails signature verification as expected for unsigned output.

Text logs are sanitized: user-profile/host labels and bearer/token/pairing-code patterns are redacted where present. Raw logs, the phone screenshot and private disposable runtime profiles remain under ignored .tools only. No private signing key, production phone credential or private runtime configuration is included.

Use artifacts.json to identify the final ZIP/installer/stage. Other intermediate .tools stage folders are not approved artifacts. All normal runtime windows/processes created for these tests were stopped through their ownership-aware supervisor. Clean VM installer/logon, authenticated physical USB/Wi-Fi, hardware writes/calibration, sleep/resume, old Android, long soak and release signing remain separate required validation.
