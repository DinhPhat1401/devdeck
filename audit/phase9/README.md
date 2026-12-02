# Phase 9 isolated audit evidence

These harnesses are deliberately outside product projects. They demonstrate expected contracts that the audited source violates; they are not product fixes. Do not copy them into a release branch and then describe the original suite as passing. Baseline: commit7880e26b785acdcdcb387d1536fb38946bcf7332 plus existing dirty tree, 2026-12-03.

## Baseline build

A source copy under `P:/DevDeck/.tools/phase9-audit` excluded .git, .tools, .cache, node_modules, target, dist, bin, obj, build, .gradle, test-results, playwright-report and local.properties/log files. Run the existing script there with the local .NET10 SDK on PATH and the cached Mockito startup agent:

```powershell
$env:PATH = 'P:/DevDeck/.tools/dotnet;' + $env:PATH
$env:MAVEN_OPTS = '-DforkCount=0 -javaagent:C:/Users/jicam/.m2/repository/org/mockito/mockito-core/5.17.0/mockito-core-5.17.0.jar'
$env:NuGetAudit = 'false'
& P:/DevDeck/.tools/phase9-audit/scripts/build.ps1
```

NuGet advisory checking was performed **separately**, not claimed from restore with NuGetAudit=false. Exact ordinary build log: evidence/phase9-build.log. All baseline assertions passed. Inno build used:

```powershell
& P:/DevDeck/.tools/phase9-audit/scripts/build-installer.ps1 `
  -ReleaseDirectory P:/DevDeck/.tools/phase9-audit/dist/windows/DEVDECK-1.8.5-rc-c723a402b3aa4794b66f58398f32f340 `
  -IsccPath P:/DevDeck/.tools/inno-7.1.1/ISCC.exe
```

No installer was run. No APK was installed. Physical ADB inventory was read-only and serial-redacted.

## Reproductions added after baseline build

1. Copy contracts.test.ts to isolated frontend/src/phase9-audit.test.ts. From that frontend run `node_modules/.bin/vitest.cmd run src/phase9-audit.test.ts`. Actual: two failures (missing top-level timestamp, empty history). It calls the production browser SSE parser with an in-memory response shaped like the backend record; it does not claim a live backend/native integration test.
2. Copy SensorContractTests.cs to isolated windows-agent/tests/DevDeck.Agent.Tests/Phase9SensorContractTests.cs. Run dotnet10 `test windows-agent/tests/DevDeck.Agent.Tests -c Release --artifacts-path .tools/phase9-sensors --filter FullyQualifiedName~Phase9SensorContractTests`. Actual: two failures (SmallData discarded, Data mislabeled B). Reflection accesses the real internal adapter; no sensors/hardware are initialized. The initial sandbox testhost could not connect; an unrestricted isolated rerun completed and produced the recorded assertion failures.
3. Copy MacroAmbiguityTests.java to isolated backend/src/test/java/dev/devdeck/macro/. Run the discovered Maven3.9 executable with `-f backend/pom.xml -Dtest=MacroAmbiguityTests -DforkCount=0 test`. Actual: one failure (UNKNOWN expected, FAILED returned). A mock action simulates WindowsAgentClient's503 mapping; no hardware or real process is touched.

Do not rerun the full baseline build in a copy containing these deliberately failing reproductions without distinguishing their results. Keep the production baseline and audit regression outputs separate. Five failures are evidence, not exceptions to weaken.

## Evidence index and limits

- phase9-build.log / phase9-installer-build.log: actual full isolated build output.
- phase9-contract.log / phase9-sensors.log / phase9-macro.log: failing audit assertions.
- phase9-npm-audit.json: one High affected build package, tar7.5.24; not a demonstrated product exploit.
- phase9-npm-production-audit.json: omit=dev query returned zero reported vulnerabilities.
- phase9-nuget-audit.json / phase9-tray-nuget-audit.json: successful feed queries with no reported vulnerable packages.
- phase9-java-audit.log: OWASP scan blocked by absent advisory DB; not a clean scan.
- phase9-existing-hashes.json / phase9-new-hashes.json: actual artifact SHA256.
- phase9-secret-scan.json: limited203-file code/config pattern scan, zero candidates; not a full entropy/history/archive clearance.
- phase9-history-pattern-scan.json: recognizable key/token pattern scan across5 accessible Git revisions, zero candidate files; not an entropy/archive clearance.
- phase9-git-status.txt: pre-audit dirty state, preserved.

No numeric code coverage, benchmark, physical-control, logon, upgrade or signed-release success is claimed by these files. See ../../docs/TEST_MATRIX.md and ../../docs/RELEASE_READINESS.md for explicit outstanding verification.
