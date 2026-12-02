# Phase 9 audit inventory

Date: 2026-12-03, Asia/Saigon. Root: `P:/DevDeck`. Baseline commit: `7880e26b785acdcdcb387d1536fb38946bcf7332` plus pre-existing uncommitted Phase 8.5/port changes. The pre-audit status captured 59 status entries; directories can represent multiple untracked files. See `audit/phase9/evidence/phase9-git-status.txt`. Existing changes were preserved. A source copy was built under `.tools/phase9-audit`; `.git`, private runtime/cache directories and generated build directories were excluded from the source copy. This establishes a rebuild from the current source, not reproducibility from the commit alone or byte-identical release reproducibility.

## Environment and manifests

| Component | Audited implementation/dependencies | Verification |
| --- | --- | --- |
| Backend | Java 21.0.11, Spring Boot 3.5.16, Maven 3.9.x, OSHI 6.8.3, Jackson/Security/Web/Validation/Actuator/Lombok via parent BOM; backend/pom.xml | clean verify; 35 tests PASS |
| Frontend | Node 24.16.0; React 19.3.1, TS 5.9.3 strict, Vite 8.4.0, Tailwind 4.3.5, Query 5.108.4, Zustand 5.1.0, Router 7.18.7, Lucide/dnd-kit; package-lock.json | npm ci/lint/unit/E2E/build PASS |
| Agent | .NET SDK 10.0.404; net10.0; LHM 0.9.6, NAudio.Wasapi 2.2.1, System.Management 10.0.2 | Release publish; 15 provider/HTTP tests PASS |
| Tray | WinForms .NET 10 Windows, separate interactive process | Release publish PASS; no tray UI tests |
| Android | Capacitor 8.6.3, Kotlin plugin, OkHttp/okhttp-sse 4.12.0, Gradle wrapper 8.14.3; min API24, target/compile36 | native compile, template unit test, debug/release assemble PASS |
| Windows scripts | PowerShell 7.6.9 host; scripts require 7.4+; DPAPI, interactive supervisor and optional Task Scheduler | compiled package; no startup modification |
| Installer | Inno Setup 7.1.1; per-user RC 1.8.5 | compiled PASS, unsigned; no install/uninstall |

Frontend lockfile pins the installed graph; several Capacitor manifest entries use caret ranges. Java uses a BOM, .NET uses explicit direct versions but no complete locked transitive graph. Android dependency versions are explicit, not a complete verified offline dependency closure. There is no claim that all future restores are bit-for-bit reproducible.

## Directory and responsibility map

| Area | Evidence paths and responsibility |
| --- | --- |
| Spring API/security | backend/src/main/java/dev/devdeck/api; consistent response envelope/filter/controller boundaries |
| Telemetry/resource policy | backend/src/main/java/dev/devdeck/system; OSHI interval deltas, one cached snapshot, SSE, demand leases |
| Hardware client | backend/src/main/java/dev/devdeck/control; authenticated bounded loopback calls |
| Pairing/connection | backend/src/main/java/dev/devdeck/connection; stable identity, token hashes, one-time invitation, optional TLS connectors |
| Apps/automation | backend/src/main/java/dev/devdeck/apps and macro; local registry, action validation, execution ledger and managed ownership |
| Custom dashboard | backend/src/main/java/dev/devdeck/dashboard; revisioned atomic layout persistence |
| React | frontend/src/api.ts, features/, components/; typed REST, central transport/query, widgets, preferences/history |
| Native Android | frontend/android/app/src/main/java/com/devdeck/app; encrypted credentials, TLS pins/network routing, window lifecycle |
| Agent | windows-agent/src/DevDeck.Agent; isolated audio/WMI/DDC-CI/hotkey/ADB/sensor providers |
| Desktop | windows-agent/src/DevDeck.Tray; scripts/start.ps1, stop.ps1, autostart.ps1, production-common.ps1 |
| Packaging | scripts/build.ps1, build-android.ps1, build-installer.ps1; installer/DEVDECK.iss |
| Tests | backend/src/test; windows-agent/tests; frontend/src/**/*.test.ts; frontend/tests; Android app/src/test and androidTest |
| Shared documents | README; docs/ARCHITECTURE, REQUIREMENTS, API, SECURITY, HARDWARE, ANDROID, CONNECTIVITY, ROADMAP, PROGRESS, RESOURCE_MANAGEMENT, PERFORMANCE, BENCHMARK, WINDOWS_INSTALLER, PRODUCTION and DIAGNOSTICS |

## Feature disposition

| Status | Features/evidence |
| --- | --- |
| Implemented and verified automatically | compilation/package assembly; tested app allowlists, authentication rejection, layout validation/revision, macro sequencing/cancellation/restart policy, route-selection logic, bounded history, resource-mode rules |
| Implemented but not physically verified in this audit | audio, mic, internal/external brightness, media, G-Helper dispatch; Keystore/TLS route behavior on device; battery/dGPU residency; tray/logon; real Windows install/upgrade |
| Partially implemented/verified | pairing revokes new requests but not existing SSE; macro error uncertainty; desktop logon bootstrap; diagnostic measurements without controlled Phase 9 benchmark |
| Broken by source/reproduction | real SSE-to-Metrics contract; pinned NVIDIA VRAM mapping/unit contract; stale debounce generation handling; stale tray state |
| Missing verification assets | meaningful native Kotlin plugin unit/instrumentation coverage (current local Android test is 2+2=4); live backend-to-React SSE contract; clean VM upgrade matrix; complete Java/Android dependency scan; full third-party license inventory |
| Environment/scope limits | no approved clean Windows VM; no production Android signing identity supplied; no intrusive/device mutation tests; no Java local advisory database |

## Release artifact inventory

Existing artifacts were hashed and not overwritten. Isolated rebuilt artifacts have the same RC version but different hashes; they are audit outputs, not a newly approved release. Build provenance cannot be identified by version alone. Files and SHA-256 values are recorded in [release readiness](RELEASE_READINESS.md) and `audit/phase9/evidence/phase9-*-hashes.json`. Rebuilt ZIP manifest: **108 entries, zero mismatches**.

APK metadata inspection: com.devdeck.app, versionCode9/versionName1.8.5-rc, min24/target36, INTERNET and ACCESS_NETWORK_STATE plus generated non-exported receiver permission. Existing debug APK verifies with one v2 signer; existing release APK fails signature verification as expected for an unsigned release. Installer Authenticode status: NotSigned. Production manifest disables backup/cleartext; Capacitor uses bundled assets and no server.url. Exact device performance and release installability still require signed-device validation.

## Audit changes and retained evidence

Only eight requested audit documents, the appended PROGRESS entry, and isolated `audit/phase9` harness/evidence additions were made. No product fixes, commits, publication, installation or startup changes. Raw build/harness logs and dependency responses are retained locally in `audit/phase9/evidence`. Potential secrets were not reproduced. See SECURITY_AUDIT for scan boundaries.

Final preservation check compared163 original product source/configuration files against their baseline source-copy counterparts: zero differences. Eight audit-document internal link checks passed; matrix contains94 distinct physical scenario IDs. These document/preservation checks do not add to product test counts.
