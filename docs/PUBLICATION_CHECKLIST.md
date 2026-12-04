# Publication checklist — 1.10.0-rc.1

Resume source fixes have scoped regression evidence; see PHASE11_RESUME_REPORT.md. The existing candidate files below predate them. Repackage and re-verify corrected source after required decisions; do not publish old artifacts as remediated. Two conditional Spring matches/maintenance review, signing/license/native clearance and physical/clean-install gates remain open.

**NOT READY. Explicit owner approval is required for publication.** Phase10.1 was pushed as14f6c14; Phase11 is not automatically committed/pushed. No tag/release/asset upload/visibility change has occurred.

## Mandatory gates

- [ ] Close RA-101-001–004 and affected re-audit; passing baseline tests do not waive findings.
- [ ] Complete exact-candidate human QR/approval, Wi-Fi/USB/failover/DHCP/revocation and required hardware matrix.
- [ ] Complete clean Windows install/upgrade/uninstall/logon/Tray GUI and fresh Android UI/update smoke.
- [ ] Obtain authorized legitimate Windows/Android signing; verify final bytes. Debug signer is not production; unsigned APK is not installable.
- [ ] Owner approves project license; clear Mono/native/MPL/LGPL redistribution/corresponding-source obligations.
- [ ] Verify runtime provisioning and current Android distribution requirements for intended region/channel.
- [ ] Build from reviewed committed source; record exact revision/environment, scan dependencies/history/packages, independently check provenance.
- [ ] Finalize metadata/hash after signing/repackaging, repeat affected exact-byte smoke, then update all gates.

## Recommended repository information (not applied)

Description: A local Windows desktop control and hardware monitoring platform with a customizable Android controller, secure pairing, USB-first connectivity, and automatic Wi-Fi fallback.

Topics: windows, android, spring-boot, dotnet, react, capacitor, hardware-monitoring, stream-deck, macro, desktop-control, usb, wifi.

Current tag recommendation after approval: **v1.10.0-rc.1**. Title: **DEVDECK v1.10.0-rc.1 — Evaluation Candidate (NOT READY)**. No tag is created. Preserve the existing1.10 line and increasing Android code rather than reset to suggested1.0.0. A later stable1.10.0 tag needs actual completed gates and deliberate version/code update, not renamed unsigned files.

## Exact owner-operated sequence

1. Stop while mandatory gates are open. Review RELEASE_BUILD_REPORT, manifest, signatures, checksums, scope and licensing. Approve the precise revision/assets/channel separately from ordinary source push permission.
2. After authorization, commit/push reviewed source, rebuild clean and review provenance. Do not claim a dirty snapshot equals a release commit.
3. Only after explicit tag approval, owner creates an annotated approved tag against the exact reviewed commit and pushes that tag. No script here creates/pushes tags.
4. GitHub Releases → Draft a new release → select approved tag/target. Copy English RELEASE_NOTES, choose candidate title and pre-release; do not mark evaluation as Latest/First Stable. No repository visibility change.
5. Attach only approved actual files listed by manifest/hash. Current generated names, when built: `DEVDECK-Setup-v1.10.0-rc.1.exe`, `DEVDECK-1.10.0-rc.1-release-unsigned.apk`, `DEVDECK-1.10.0-rc.1-debug.apk`, `DEVDECK-1.10.0-rc.1-windows.zip`. Do not offer unsigned/test APK as production. Withhold publication while blockers remain. Future legitimately signed APK needs accurate name/status and re-finalization.
6. Include SHA256SUMS, release-manifest.json, RELEASE_NOTES, THIRD_PARTY_NOTICES, runtime-dependencies.json, dependency inventory, SBOM and required notice/corresponding-source material. Exclude keys/profiles/raw diagnostics. GitHub provides source archives; do not upload redundant manual source ZIPs.
7. Independently download/verify exact final signed assets in the authorized clean environment. Owner reviews the draft and, only after final approval, clicks Publish. No release-publication workflow exists here.

Official [GitHub release instructions](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository) cover draft/tag/assets/pre-release controls. Documentation is not authorization to execute those steps. Checksums verify bytes, not origin without trusted signatures/authenticated delivery.

## CI and credentials

`.github/workflows/verify.yml` runs Windows software verification on pull requests. Only explicit workflow_dispatch with prepare_candidate=true retains a seven-day workflow artifact, not a GitHub Release. No push/tag trigger, contents-write permission, signing secrets or hardware commands. New remote CI is NOT RUN until a recorded GitHub execution exists. Hosted runners cannot replace actual phone/audio/monitor/USB/sleep/logon validation.

Future signing automation needs owner-approved protected environment/secret manager, limited permissions and deliberate dispatch in a separately reviewed change. Never put signing keys/passwords in source, generic caches, logs or artifact uploads. Do not turn verification into publish-on-commit.
