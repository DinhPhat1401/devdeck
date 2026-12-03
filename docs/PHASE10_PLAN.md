# Phase 10 implementation plan

Baseline checkpoint: da74c37 (Phase 9.2), pushed explicitly at the owner's request before this work. Historical audit, remediation and pairing reports were reviewed. Preserve the current local Host/Controller architecture, owner boundary, crypto identity, single transport manager, cached telemetry and single C# ADB owner.

1. Hardware: add a versioned six-state capability view derived from cached telemetry and actual control observations; make ASUS/G-Helper optional and manufacturer-gated; test generic/no-battery/no-GPU/no-sensor cases without fabricated values.
2. Installation: version/backup production configuration safely, add native tray first-run/dependency/readiness/configuration guidance, local application discovery/approval and generic inactive workspace/dashboard templates. Never give remote controllers application-registration authority.
3. Controller: show first-run onboarding, support explicit disconnect/reconnect/replacement while preserving isolated Host credentials, pin an explicit WebView build baseline and document the actual API/ABI/WebView evidence.
4. Distribution: target a documented Windows x64 candidate; preserve mutable data/identity during upgrade and explicit retention at uninstall. Generate dependency/runtime inventories, notices and SBOM from resolved artifacts. Keep project license unselected pending owner approval and do not redistribute unchecked external runtimes/ADB/G-Helper.
5. Public-source review: scan current Git content and reachable history without printing secrets; sanitize current personal paths/diagnostics where found, retain audit facts and document history exposure/owner actions. Never rewrite history or publish.
6. Validation: component/security/migration tests, three browser viewports, Android debug/release plus authorized physical Xiaomi tests in isolated profiles, Windows package/lifecycle smoke and installer compile. Mark untested hardware, OS versions, Wi-Fi, VM lifecycle, signing, licensing and independent re-audit gates explicitly. Next phase remains 10.1.

No Phase 10 commit/push, repository-visibility change, release upload, automatic third-party installation or project-license selection is authorized by this plan.
