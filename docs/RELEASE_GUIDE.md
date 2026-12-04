# Release guide

## Phase11 candidate pipeline (current)

Run check-release-version.ps1 and build-release.ps1 -IsccPath <approved-ISCC.exe> with the documented toolchain. This delegates existing full builds and produces `dist/release/1.10.0-rc.4`, manifest/checksums, unsigned installer/APK and debug test APK. It does not skip tests, sign, install, tag, push or upload. Existing destination must be deliberately preserved/moved before another run. Version source is config/release.json; component version check fails closed, Android code15 follows12. Do not reset to1.0.0 or silently replace signing identity. See RELEASE_BUILD_REPORT.md, RELEASE_NOTES.md and PUBLICATION_CHECKLIST.md. Current state NOT READY: remediation, physical/install tests, signing and licensing still required.

Use a reviewed clean commit for any later publication. Current uncommitted Phase11 source is recorded as baseline plus exact source-manifest hashes, never a fabricated clean revision. Run verify-release.ps1 after finalize-release.ps1; **repeat finalization and smoke after any legitimate signing/repackaging**. Checksums do not authenticate origin. No byte-for-byte reproduction has been proven. New CI is not remotely verified until actually run; hosted runners cannot replace hardware tests.

Authorized Android signing: owner deliberately creates/obtains a release key outside Git using official Android Studio tooling, restricts access, makes encrypted offline backups and preserves certificate/key continuity. Use existing build-android.ps1 -SigningKeystore <private-path> -KeyAlias <alias> only after authorization, enter passwords through official secure tooling rather than source/logs, verify with apksigner, then stage accurately labelled signed bytes and re-finalize. Do not generate/overwrite keys as part of build. Unsigned release APK remains build-only. Existing debug updates require the matching debug signer; production migration needs an explicit supported plan, not data deletion. [Official signing](https://developer.android.com/studio/publish/app-signing), [signature verification](https://developer.android.com/tools/apksigner), [versionCode updates](https://developer.android.com/studio/publish/versioning).

Current official distribution guidance reviewed2026-12-03: [developer verification](https://developer.android.com/developer-verification), [November2026 update](https://developer.android.com/blog/posts/android-developer-verification-2027). Protections began for participating stores in Brazil/Indonesia/Singapore/Thailand on September30,2026; global phased expansion begins January2027. Approved ADB/official advanced flow and limited-distribution options have their own requirements; owner must verify intended country/channel/account/signing registration. Do not assume every sideload is forbidden or bypass platform protections. No Play/GitHub publication was attempted.

Windows code signing needs legitimate owner-authorized credentials and approved signing tooling; never invent a certificate. Unsigned candidate may trigger reputation/security warnings; do not disable SmartScreen. Runtime distributions remain external unless separate redistribution permission is verified. Source license remains owner-pending; MIT and Apache-2.0 options have different attribution/patent/NOTICE terms. No license is applied here; clearing dependencies is separate from choosing the project license.

---

## Historical Phase10 recipe

Phase10 produces internal candidates only; RELEASE_READINESS.md is authoritative. Do not publish while signing, source license, third-party redistribution, independent security or physical acceptance gates remain open.

Use prepare-release-source.ps1 from the repository to create a new empty direct child of workspace/.tools. It copies tracked plus nonignored working source, excludes generated verification evidence/caches and rejects private paths/reparse points. SOURCE_MANIFEST.json records input hashes. Build from that sanitized source snapshot, excluding private profiles and local environment/SDK files. Restore pinned dependencies from approved sources. Run tests; generate license evidence; build React assets, Spring JAR, framework-dependent win-x64 Agent/tray and Android variants. Use build.ps1, build-android.ps1 and build-installer.ps1. ReuseVerifiedBuild requires separate evidence for the matching snapshot, never skipped verification.

Java/.NET/PowerShell/ADB/drivers are external, not redistributed. Normal production uses bundled web assets with Spring and a bundled Android dashboard, no Node/Vite server. ZIP timestamps and SHA256SUMS are controlled; this is a reproducible recipe, not a claim of bit-for-bit identity across arbitrary toolchains/signatures.

Export Maven JSON tree and Android releaseRuntimeClasspath, then run dependency-inventory.mjs. Explicit metadata-only fetch helpers retrieve authoritative POMs/pinned notices; no installer/code is executed. prepare-notices.ps1 bundles notices into Controller assets; build.ps1 includes Windows notices. Inventory includes test/build/non-Windows resolved components; compare against actual package files. Clear MPL covered-source availability, embedded PawnIO LGPL obligations and legacy Mono.Posix terms before redistribution.

## Android signing/update

No authorized release keystore/password was supplied. Release is explicitly unsigned; existing debug signing is for authorized tests, not a production identity. Stable package com.devdeck.app, versionName1.10.0-rc, code11. Unsigned APK is not directly installable.

The owner must deliberately create/obtain a legitimate signing key outside Git, protect access, back it up securely offline and preserve it for updates. Use official Android Studio/signing tooling. Never commit key/password or silently generate a new identity. build-android.ps1 accepts explicit SigningKeystore/KeyAlias and delegates signing to apksigner; verify certificate/digest and signed output. Compatible in-place updates need the same signing identity and appropriate versionCode.

Official [app signing](https://developer.android.com/studio/publish/app-signing), [apksigner](https://developer.android.com/tools/apksigner) and [developer verification](https://developer.android.com/developer-verification) reviewed 2026-12-03. Current guidance describes protections starting September30,2026 in participating stores in Brazil/Indonesia/Singapore/Thailand on certified devices, with wider rollout planned for2027. Check current region/store policy before intended distribution. Approved ADB and Android's official advanced sideload flow are distinct authorized paths; do not bypass protections or assume every sideload is forbidden. No Google Play publication is performed.

## Windows/publication

The Inno candidate is unsigned. Public distribution needs owner-authorized legitimate signing and provenance review. Validate clean install, upgrade preserving private state, both uninstall retention choices, logon/session behavior and network matrix in disposable environments. Never delete shared runtimes.

Record actual artifact paths, source snapshot hash, SHA256, signing status, test counts, dependency/license inventory and physical limits. No automatic upload, release, public repository change, commit/push, history rewrite or force-push. Next: Phase10.1 Final Integration, Physical Validation and Independent Release Re-Audit.
