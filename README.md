# DEVDECK

## Phase 9.2 connection update

Start the existing Windows Host, then use its native tray to register your explicit USB phone, enable an optional private LAN adapter, open a short-lived QR and approve the Android request. No fixed LAN IP/source editing is required. Read [PAIRING.md](docs/PAIRING.md) before upgrading: old permanent controller tokens require secure re-pairing, while normal certificate renewal preserves the Host key. Java 21, ASP.NET Core Runtime 10, .NET Desktop Runtime 10 for the tray and PowerShell 7.4+ remain required; Node.js is not a production runtime dependency. This working tree requires independent re-audit before release.


DEVDECK is a local control center for a Windows workstation. The primary client is an installable Android APK with USB-first ADB Reverse connectivity and authenticated Wi-Fi fallback. The React dashboard also runs in a desktop browser for development. Windows hardware features are capability-gated and unavailable readings remain explicit.

## Prerequisites

- Windows 10/11, PowerShell 7.4+, Java 21, Maven 3.9.x, Node.js 24 LTS, and .NET 10 SDK.
- For Android builds: Android Studio with Android SDK Platform 36 and SDK Platform Tools (`adb.exe`). Gradle runs through the checked-in wrapper.
- Microsoft Edge for the Playwright browser suite. First restore requires package access.
- The Agent must run under the signed-in interactive Windows user. Do not run it as a Windows service or elevate it.

The Android APK uses minimum SDK 24 (Android 7.0) and bundles the Vite app locally so the dashboard opens without a server or Internet connection. This is the selected compatibility baseline; validate it against the target phone before deployment.

## Development startup

From the repository root in PowerShell 7:

```powershell
./scripts/setup.ps1
./scripts/build.ps1
./scripts/dev.ps1
```

The startup script launches the backend, Windows Agent and Vite on loopback and prints two session credentials: a browser device token and a one-time Android pairing code. Treat both as secrets; the pairing code expires after ten minutes. In a browser, open [the local dashboard](http://127.0.0.1:5173), go to **Settings → Device access**, and enter the printed browser token. Stop the processes with Ctrl+C in the startup terminal. Do not start `scripts/dev.ps1` while any of its ports are already in use.

| Component | Development address | Purpose |
| --- | --- | --- |
| Spring Boot API | `127.0.0.1:10000` | Dashboard API and debug USB loopback target |
| React and Vite | `127.0.0.1:5173` | Browser development shell and API proxy |
| Windows Agent | `127.0.0.1:8765` | Authenticated internal hardware API |
| Optional LAN HTTPS | configured private IP `:8443` | Paired Wi-Fi transport; disabled by default |
| Optional USB HTTPS | `127.0.0.1:8444` | Release-safe ADB Reverse target; disabled by default |

The ordinary Spring listener and the Windows Agent stay on loopback. The optional Wi-Fi listener requires explicit TLS configuration and binds only to an assigned RFC1918 or IPv6 ULA address. Do not expose any DEVDECK port to the public Internet.

## Build and test

```powershell
./scripts/build.ps1
npm.cmd --prefix frontend run e2e
```

The build script runs Maven verify, ESLint, Vitest, strict TypeScript/Vite production build, Edge Playwright tests, .NET Release build/xUnit, and Android Gradle debug and release APK builds when SDK Platform Tools are available. Playwright uses a temporary production preview on `127.0.0.1:5174`; it does not replace the dashboard on port 5173.

APK outputs:

- Debug: `frontend/android/app/build/outputs/apk/debug/app-debug.apk` (loopback cleartext is allowed only in this debug build).
- Release: `frontend/android/app/build/outputs/apk/release/app-release-unsigned.apk` (cleartext remains disabled; sign it with your own protected release key before distribution).

## USB development connection

1. Start the development stack and keep its terminal open. Note the one-time pairing code.
2. Connect one Android phone with a USB data cable, unlock it and approve the USB debugging prompt.
3. Run `./scripts/connect-usb.ps1`. It lists physical authorized USB candidates and requires an explicit selection. Its development defaults map phone port 10000 to host port 10000. A charging cable by itself is not an ADB connection.
4. Install the debug APK from the phone or run `adb install -r frontend/android/app/build/outputs/apk/debug/app-debug.apk` from the workstation.
5. In DEVDECK, open **Connection**, pair with `http://127.0.0.1:10000`, use the same USB address, enter the one-time code, and leave the Wi-Fi address blank for development. Release APKs do not permit this HTTP setup.
6. The header reports USB Connected only after the paired server identity, authenticated request and Agent-managed ADB tunnel all agree.

Use `./scripts/check-usb.ps1` to inspect the selected tunnel and `./scripts/disconnect-usb.ps1` to remove only the DEVDECK-owned reverse mapping. See [Android setup](docs/ANDROID.md) and [connectivity/security details](docs/CONNECTIVITY.md) for production HTTPS setup and troubleshooting.

## Browser and hardware notes

The dashboard uses session-only browser credentials; Android tokens are encrypted with Android Keystore and are never placed in WebView localStorage. See [API contracts](docs/API.md) for pairing, diagnostics, telemetry and command status. Audio, display, sensor, media and G-Helper behavior is capability-based. No sensor readings are fabricated. See [hardware validation](docs/HARDWARE.md) before testing actual controls.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Requirements and acceptance checks](docs/REQUIREMENTS.md)
- [API contracts](docs/API.md)
- [Security and token handling](docs/SECURITY.md)
- [Hardware compatibility and validation](docs/HARDWARE.md)
- [Android application setup](docs/ANDROID.md)
- [USB/Wi-Fi transport and pairing](docs/CONNECTIVITY.md)
- [Roadmap](docs/ROADMAP.md)
- [Progress and verification results](docs/PROGRESS.md)
- [Project instructions](AGENTS.md)

## Phase 6 automation

Use **Macros** to build and run a sequence and **Coding Workspace** to activate locally configured profiles, manage development processes and check service health. See [configuration, examples and physical validation](docs/MACROS.md).

## Custom dashboard

Open **Dashboard → Edit layout** to customize the board. Use **Settings → Appearance and device** for local themes and Android display options. See the [dashboard guide](docs/DASHBOARD.md).

## Windows production release

Install, start, pair, benchmark or uninstall using the [production guide](docs/PRODUCTION.md). The Windows ZIP and Android APK are separate artifacts.

## Phase 8.5 release candidate

Use the native notification-area tray for lifecycle, pairing, diagnostics and monitoring mode. See [resource management](docs/RESOURCE_MANAGEMENT.md), [performance](docs/BENCHMARK.md), and [Windows installer](docs/WINDOWS_INSTALLER.md). The release candidate is pending independent Phase 9 validation.
