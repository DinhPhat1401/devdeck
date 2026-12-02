# Phase 8.5 baseline

The working tree already contained changes to Phase 8 progress, the PowerShell USB parser and the Agent USB parser. The baseline copied and preserved those changes. Production had a PowerShell supervisor, interactive scheduled-task scripts, signed-or-unsigned Android build support, a Windows ZIP, loopback ADB handling, bounded diagnostics and a shared SSE sender. There was no native tray or installer. The backend sampled OSHI and requested Agent sensor snapshots each second regardless of demand. The Agent also sampled its provider each second. Windows GPU polling was opt-in.

## Commands

A clean source copy ran scripts/build.ps1 (npm ci, ESLint, Vitest, Playwright/Vite, Maven clean verify, .NET Release xUnit/publish, and Gradle assembleDebug/assembleRelease). Maven used the locally resolved Mockito 5.17.0 javaagent and forkCount=0. The measurement used the extracted Phase 8 release with setup/start/stop on separate loopback ports, diagnostics.ps1 -SampleSeconds 10 and jcmd GC.heap_info.

The first detached startup failed before the Agent health gate. Agent logs show that its listener started and the supervisor shut it down. The foreground retry reached both health gates and stopped cleanly. The exact initial startup failure was not captured. This is a startup reliability risk, not a reproduced hard failure on retry.

## Measurements

Phase 8 USB-only, warmed loopback smoke profile, no connected clients, ten-second process delta. CPU is a share of all logical processors. Working set is total resident working set including shareable pages.

| Component | CPU | Working set bytes | Private bytes | Threads |
| --- | ---: | ---: | ---: | ---: |
| Spring Boot | 0.29% | 274100224 | 322641920 | 97 |
| Windows Agent | 0.08% | 73707520 | 32235520 | 42 |

The JVM reported 83,968 KiB committed and 40,904 KiB used G1 heap. The original Phase 8 physical USB sample recorded 44/67/67 ms RTT p50/p95/p99 with 12 requests. This historical USB sample is not directly comparable to Windows loopback.

Baseline verification passed 33 Maven tests, 21 Vitest tests, 18 Playwright cases, and 14 xUnit tests. Both Android APK configurations assembled and the Windows ZIP was built. Connected Android instrumentation, dedicated installer testing and long-duration baseline profiling were not part of the Phase 8 build script.
