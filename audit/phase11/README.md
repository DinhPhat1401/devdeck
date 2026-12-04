# Phase11 candidate preparation evidence

Baseline: Phase10.1 checkpoint14f6c14be206ff930fd7d326c071f549ecd1228b, explicitly pushed before work. This phase changes release engineering/version metadata only; no product remediation, publication/tag/visibility change or automatic Phase11 commit/push. Overall **NOT READY**, candidates1.10.0-rc.1/code12. See docs/RELEASE_BUILD_REPORT.md and docs/PUBLICATION_CHECKLIST.md.

## Actual recipe and local evidence

`scripts/build-release.ps1 -IsccPath <approved-ISCC.exe>` runs version/release-guard tests, validates toolchain/locks/checksum, prepares a sanitized snapshot, invokes existing full build.ps1 without skip/reuse, compiles installer, verifies APK metadata/signatures/assets/privacy and generates manifest/SHA256. In the restricted runner, Maven used an existing matching Mockito javaagent and forkCount0; no Java/Agent tests were disabled. Toolchain and exact source hashes are in the generated release manifest/source-manifest. External dependency caches were reused; this is not a clean OS or bit-identical double-build claim.

First build and portable smoke passed, but review found stale API/SBOM version metadata. First candidates were preserved privately in ignored `.tools/phase11-first-candidate`. Version metadata was corrected and the full pipeline repeated. Only the **last** directory `dist/release/1.10.0-rc.1` and its hashes count as final candidate evidence. No older intermediate hash is represented as final. Production signatures remain unavailable.

Private local logs: `.tools/phase11-pipeline.log` (first), `.tools/phase11-final-pipeline.log` (last orchestration), `.tools/phase11-build-*.log` (test/build/installer streams), `.tools/phase11-smoke-final.log` (last exact ZIP fixture). Raw logs/profiles can contain user identifiers and are not tracked/distributed. Sanitized `evidence/` records actual final hashes/results, dependency/CI/history review and limits. See docs/RELEASE_BUILD_REPORT.md for exact actual paths/counts.

Commands used for supplementary checks:

```powershell
./scripts/check-release-version.ps1
./scripts/tests/release.tests.ps1
./scripts/verify-release.ps1 -CandidateDirectory P:/DevDeck/dist/release/1.10.0-rc.1
./audit/phase11/package-smoke.ps1 -CandidateDirectory P:/DevDeck/dist/release/1.10.0-rc.1
node scripts/tests/history-review.mjs audit/phase11/evidence/history-review.json
# In the isolated built source:
# npm audit --json
# dotnet list <solution-or-tray-project> package --vulnerable --include-transitive --format json --source https://api.nuget.org/v3/index.json
# Maven dependency:tree -DoutputType=json -DoutputFile=<private graph JSON>
# Gradle :app:dependencies --configuration releaseRuntimeClasspath --no-daemon --console=plain
node audit/phase101/dependency-check.mjs .tools/phase11-maven-tree.json .tools/phase11-android-deps.txt audit/phase11/evidence/osv-queries.json
```

Dependency inputs are unchanged between the two version-metadata builds; equivalence evidence ties fresh advisory checks to final inputs. OSV144 coordinates/zero errors match21 IDs/five packages, same as Phase10.1; no claim of21 proven exploits. npm/NuGet successful feeds report no vulnerable packages in scanned projects. Java/runtime/legal/physical acceptance is not cleared by those results. Historical private-path example in reachable Git history remains disclosed; no new confirmed credential exposure or invented rotation/history rewrite.

## Safety and limitations

Package-smoke extracts and verifies the actual final portable ZIP, initializes a disposable private profile on19880/19865/19844/19843 (LAN disabled, no phone selection), reuses the existing harmless production protocol smoke, checks actual API/SBOM version, web assets, backend/Agent health, restart/identity retention and controlled stop. No installer/APK installation, actual phone mapping, real hardware control, Windows startup/firewall mutation or disruptive macro. A portable loopback smoke is not clean installer GUI, physical Wi-Fi/USB/switch, production Android signing or hardware certification.

CI YAML parsed using an isolated yaml2.8.2 tool (install scripts disabled) and read-only/manual-trigger checks. Initial attempts lacked a parser, then an assertion incorrectly treated an empty valid pull_request mapping as false; corrected existence check passes. These were verification-tool issues, not successful remote CI runs. Official action SHAs and Gradle archive checksum were read from primary sources. No workflow was dispatched/uploaded remotely.

Required physical/installation tests, four findings, signing, owner project-license decision and Mono/native obligations remain open. Exact final release decision: NOT READY. Do not use this evidence to bypass release gates or platform protections.
