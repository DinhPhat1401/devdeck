# Release guide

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
