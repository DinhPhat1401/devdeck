# Phase11 release preparation

Baseline14f6c14 (explicit Phase10.1 checkpoint push); initial release gate NOT READY. Only release engineering, no product remediation/features. Preserve all audit evidence. Product version1.10.0-rc.1, code12; no1.0 reset, tag or signing identity generation.

1. Review prerequisite audits and current scripts/configuration; retain four findings and missing physical/signing/license gates.
2. Align versions/identifiers, lock supported build inputs, add candidate orchestration/final integrity verification with non-destructive regression fixtures.
3. Build from sanitized current-source snapshot, run existing full tests and compile installer/APKs, inspect actual bytes/signatures/privacy; do not install or operate real controls.
4. Record source state/environment/commands/results/dependency metadata, package manifest and actual SHA256; optional owned packaged smoke only with disposable credentials/ports, never claim clean OS/physical Wi-Fi.
5. Prepare accurate README, notices, release notes, publication checklist and Windows CI with manual candidate retention; no external execution/publication/visibility/tag or automatic Phase11 commit/push.
