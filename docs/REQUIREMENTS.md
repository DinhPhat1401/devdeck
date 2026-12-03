# Requirements and acceptance checks

## Preserved foundation

- Java 21/Spring Boot/Maven backend with standard `ApiResponse`, validation, security, Actuator and centralized errors.
- React/TypeScript strict mode/Vite dashboard, Tailwind, reusable feature modules, typed API, TanStack Query and responsive landscape/portrait layout.
- Interactive .NET 10 Windows Agent on loopback, provider-based hardware capabilities and authenticated Spring-to-Agent calls.
- OSHI interval telemetry, LibreHardwareMonitor sensors, shared one-second snapshots and authenticated SSE.
- Browser-based dashboard remains available for development through the Vite API proxy.

## Phase 5.5 Android client and connectivity

The primary mobile client is an installable Capacitor Android app built from the same React application. It includes Kotlin native HTTP/SSE, AES-GCM Android Keystore-backed pairing, manual paired-server addresses, USB-first ADB Reverse, Wi-Fi LAN fallback, route preference, reconnection, telemetry lifecycle and a Connection Settings page. The locally bundled UI is available without a backend or Internet.

| Requirement | Acceptance evidence |
| --- | --- |
| Android project reuses Vite build; no remote `server.url` | Capacitor config review and Gradle debug/release APK builds |
| Portrait/landscape and small touch targets | Edge Playwright at 640×360, 800×360 and 360×640; physical phone still required |
| Debug cleartext is loopback-only; release cleartext is disabled | Debug/release manifests and native URL validation; APK inspection |
| Credentials are encrypted in Keystore and absent from JS/localStorage | Plugin code review and no token returned across bridge |
| Pairing is expiring, one-time, rate-limited and revocable | Spring unit/integration tests and authenticated pairing routes |
| USB uses one explicitly selected physical device and owned reverse map | PowerShell selection/ownership logic, Agent parser tests; physical USB validation pending |
| Wi-Fi is authenticated, pinned HTTPS over Android Wi-Fi only | Native network-specific client and restricted Spring connector; local LAN validation pending |
| USB is not inferred from charging or Wi-Fi association | Server identity + authenticated status + Agent tunnel predicate |
| Auto/USB-only/Wi-Fi-only, hysteresis and bounded reconnect | Vitest decision/backoff/single-flight/identity tests; physical switch timing pending |
| Side effects are not replayed after ambiguity | Browser/native command UUIDs, operation-scoped backend idempotency and unknown status tests |
| One native SSE stream; obsolete samples are rejected and history bounded | Kotlin stream ownership, generation tests and existing Spring SSE tests |
| Connection status and error details are visible | Persistent header indicator and dedicated Connection page |
| Setup/build/test instructions are reproducible | README, Android/connectivity guides and `scripts/build.ps1` |

## Safety and data requirements

Never fabricate hardware readings or successful operations. Unknown applications cannot be launched. Public APIs never accept executable paths, arbitrary arguments, shell commands or arbitrary ADB commands. The Agent is never exposed directly on the LAN or elevated automatically. Wi-Fi is optional and disabled by default; the enabled listener accepts only a specific private local address over TLS. Browser development remains loopback-only.

The Android target minimum is API 24 (Android 7.0), selected as the compatibility assumption for this project. Physical phone compatibility, actual ADB data transport, Wi-Fi certificate trust and hardware controls must be validated on the target devices before distribution.

## Build checks

`scripts/build.ps1` runs Maven verify, ESLint, Vitest, strict TypeScript/Vite, Edge Playwright, .NET Release build/xUnit and Android Gradle debug/release tasks when an SDK is detected. See `docs/PROGRESS.md` for observed results, not expected results. No Phase 6 features are included in Phase 5.5.

## Production release

Production deployment requires Java 21, ASP.NET Core Runtime 10 and PowerShell 7.4 or newer. Node.js is a build dependency. [Windows installation and security](PRODUCTION.md).



## Phase 10 distribution constraints

Host and Controller remain independent local products. Every new Host initializes unique private identity/credentials; mutable user state is separate from application files. Hardware capabilities distinguish six states and do not assume vendor/battery/GPU/sensors. Optional G-Helper never gates ordinary startup. Owner-only application approvals are bounded, revision checked and atomic. Controller onboarding/replacement preserves Host-scoped trust; one active Host, no remote arbitrary paths/commands. Candidate target is Windows11x64 and Android min24/target36 with WebView111+; physical compatibility must be reported separately. Public readiness requires legitimate signing, owner source-license choice, third-party clearance, independent security and full installation/network/hardware validation. See PHASE10_REPORT.md, COMPATIBILITY.md and RELEASE_READINESS.md.
