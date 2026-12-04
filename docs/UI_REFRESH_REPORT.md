# Windows and mobile UI refresh — Phase11 continuation

Status: NOT READY for public release. Candidate1.10.0-rc.2 / Android code13. Presentation/performance maintenance only, not a new product phase.

## Implementation

- Shared native WinForms theme across setup, approved apps, USB, LAN, pairing and trusted-device windows. DPI scaling, OS high-contrast preservation, white QR background and large actions. Setup report and actions scroll independently.
- Responsive navy dashboard, touch-friendly portrait navigation, visible connection state, keyboard skip link, safe-area spacing and preserved dark/light/OLED/accent preferences. One shared telemetry subscription is retained; pure resource tiles are memoized.
- No automatic USB selection, pairing approval, real configuration mutation or hardware control introduced by visual changes.
- Release guard fixtures derive version/code from configuration to preserve mismatch/downgrade checks across future candidate bumps.

## Verification before packaging

Frontend lint,37 Vitest and production build PASS. Full Playwright24/24 PASS across640×360,800×360,360×640. Additional keyboard,44px portrait targets, themes,320px and1440px overflow assertions PASS. Three screenshot capture tests PASS; actual offline pages visually reviewed without fake sensors.

Native build PASS; six form constructor/theme/DPI/disabled-approval/explicit-USB contracts PASS. Actual isolated setup preview reviewed on this Windows desktop; initial DPI shrink and overlapping content corrected and rechecked. Other windows have constructor contracts, not complete visual/hardware approval-flow verification. No real pairing or Host started by preview. Earlier preview build hit locked files; a separate output directory built successfully.

## Candidate build and exact-artifact verification

In progress from sanitized source snapshot. The first packaging run stopped at one cold-load keyboard test (23/24): Tab was dispatched before React committed the page. The fixture now waits for the Home heading before testing keyboard navigation; no product focus assertion was removed, no test was skipped. The new full run has passed lint,37 Vitest,24 Playwright,59 backend,60 Agent and9 Tray tests plus existing script regressions. Android/installer/final checksum and exact ZIP smoke results remain pending until completion. Previous candidates do not prove this build.

## Remaining validation

Exact installer/Android installation, Android touch/rotation/WebView, multiple Windows DPI scales/high contrast, physical LAN/failover and clean-machine lifecycle remain unverified. Security/signing/license gates remain open. No production readiness or measured performance improvement is claimed.


## Completed rc.2 checkpoint

Full sanitized snapshot build PASS: backend59, Agent60, Tray9, Vitest37, Playwright24; Android12 JVM tests per debug/release variant and debug/release assembly PASS. Inno installer compile PASS. Package review:702 files, no configured pattern findings (limited scan, not proof of secret absence). All13 candidate checksum rows verified.

Exact ZIP protocol/web/TLS/owner-pending-approval/SSE/revocation/restart/identity-retention/owned-shutdown smoke PASS. Six form contracts also pass against the actual packaged Tray DLL. No installer/APK installation or physical transport/hardware smoke was performed.

Baseline revision:14f6c14be206ff930fd7d326c071f549ecd1228b plus source-manifest hashes (dirty working snapshot, not a clean commit). Evidence: audit/phase11/ui/evidence/package-smoke.json and packaged-theme-contract.json. Existing rc.1 backup unchanged.

| Artifact (dist/release/1.10.0-rc.2/) | Bytes | Signing | SHA-256 |
|---|---:|---|---|
| DEVDECK-1.10.0-rc.2-debug.apk | 5842415 | VERIFIED_DEBUG_TEST_IDENTITY | `1f9526a7d38374f43ebdb9958f1445594219fa2646d33bc334a36b9f7cbd3437` |
| DEVDECK-1.10.0-rc.2-release-unsigned.apk | 4566483 | UNSIGNED_NOT_INSTALLABLE | `d3092cd441fdea706a8262d4df9f52f09eb38b7d8d953a869a0bf081ecac4de5` |
| DEVDECK-1.10.0-rc.2-windows.zip | 36609973 | NOT_APPLICABLE | `4faca79924629a231529a10789d31f5e4aaac5b6ac3149953ed042cc7e3405ba` |
| DEVDECK-Setup-v1.10.0-rc.2.exe | 36461763 | NotSigned | `3b0b1f3a325128129b904855ddbe249b97ddf8d1088f8863d79ed34692bb9cbe` |

The owner subsequently requested a complete native Host UX pass. That source continuation is tracked in WINDOWS_HOST_UX_REPORT.md; rc.2 binaries remain unchanged.
