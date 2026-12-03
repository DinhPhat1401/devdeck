# Android application

## Phase 9.2 Controller onboarding

Use Connection → Scan Windows QR, select the route and requested profile, compare the shared value and approve in the Windows tray. Discovery/manual addresses alone never pair. See [PAIRING.md](PAIRING.md) for secure provisioning, renewal, migration and forgetting. Capacitor assets remain bundled; production has no remote server.url or cleartext exception. Android 7.0/API 24 remains the minimum. The offline ZXing scanner requests camera access; denial leaves the trusted payload alternative available. NSD discovery is bounded, and its records remain untrusted. Stored credentials never enter React or localStorage.

USB-only provisioning still stores the stable optional Wi-Fi URL, so an owner-enabled private LAN can be discovered later. Native DNS maintains the logical TLS hostname across endpoint changes. Wi-Fi requests bind to the actual Android Wi-Fi Network; Internet validation is not required. Dispatch age and connection generation fences discard queued controls after transport changes. An ambiguous refresh acknowledgement requires secure re-pairing.


The Android application packages the existing React dashboard with Capacitor 8. Bundled Vite assets load locally, so the shell works offline before pairing. The app uses a Kotlin native plugin for authenticated HTTP, SSE, Wi-Fi network routing and encrypted pairing. The minimum SDK is API 24 (Android 7.0); Android API 36 is the configured target. This compatibility assumption has not been checked against the physical target phone.

## Build

Install Android Studio and Android SDK Platform 36 plus SDK Platform Tools. Configure `ANDROID_HOME` or `ANDROID_SDK_ROOT`, or install the SDK under `%LOCALAPPDATA%\Android\Sdk`. Java 21 is already required for the project. From the repository root:

```powershell
./scripts/setup.ps1
npm.cmd --prefix frontend run build
Push-Location frontend
npx cap sync android
Push-Location android
./gradlew.bat assembleDebug assembleRelease --no-daemon
Pop-Location
Pop-Location
```

The automated build script performs the Capacitor sync and both Gradle tasks when Platform Tools are detected.

- Debug APK: `frontend/android/app/build/outputs/apk/debug/app-debug.apk`.
- Unsigned release APK: `frontend/android/app/build/outputs/apk/release/app-release-unsigned.apk`.

The release APK must be signed with an operator-owned protected key before distribution. No signing key is stored in the repository. Release cleartext traffic is disabled; use the HTTPS configuration below.

The Gradle wrapper pins Android Gradle Plugin 8.13.0 and Gradle 8.14.3. The Android project targets Java/Kotlin 21, minimum API 24 and target API 36. Do not configure `server.url` in `capacitor.config.ts`; it must retain the local `dist` bundle. Android icons and splash assets are project-owned resources.

## Development on one USB phone

1. Run `./scripts/build.ps1` and `./scripts/dev.ps1` from the Windows workstation. Keep the dev terminal open and note the session-only browser token and one-time pairing code.
2. Enable Android developer options and USB debugging manually, unlock the phone and connect a USB data cable.
3. Run `./scripts/connect-usb.ps1`. It lists physical authorized USB devices and asks which single device to select. Development defaults map the phone's TCP 10000 to the host's loopback TCP 10000. It does not enable wireless debugging.
4. Install the debug APK. If multiple ADB devices are attached, use the selected serial explicitly with `adb -s <serial> install -r <apk-path>`.
5. Open DEVDECK → **Connection**. For the debug APK, use `http://127.0.0.1:10000` for Pairing address and USB address, leave Wi-Fi blank, and enter the one-time code from the dev console. This cleartext exception is restricted to debug + loopback.
6. Confirm the app displays USB Connected and a recent authenticated request/telemetry time. If it says Loopback or Offline, the Agent has not verified the selected ADB tunnel.

The debug app also loads its dashboard when the Windows server is offline. Live data and controls remain unavailable until a paired connection is verified. Browser development is independent and uses Vite's same-origin API proxy.

## Release Wi-Fi and USB TLS

1. Create a protected PKCS#12 certificate/key whose SANs include the workstation's assigned private LAN hostname/IP and `127.0.0.1`. Keep the keystore/password outside Git and readable only by the local operator.
2. Use `./scripts/get-cert-fingerprint.ps1 -Keystore <path-to-p12>` and enter the secure password when prompted. Compare this SHA-256 leaf certificate fingerprint through a trusted local channel with the value entered on the phone.
3. Start Spring with `DEVDECK_NETWORK_ENABLED=true`, `DEVDECK_WIFI_BIND_ADDRESS` set to the assigned private LAN IP, `DEVDECK_TLS_KEYSTORE` and `DEVDECK_TLS_KEYSTORE_PASSWORD` set. The optional Wi-Fi listener uses HTTPS 8443; the USB loopback listener uses HTTPS 8444 by default. The usual HTTP listener stays on loopback:10000.
4. Configure Windows Firewall to allow 8443 only on the private network profile/subnet. Never port-forward it. The Spring configuration rejects public, wildcard, unassigned and loopback Wi-Fi bind addresses.
5. To use production USB, run `./scripts/connect-usb.ps1 -DevicePort 8444 -HostPort 8444`. In the release app, set pairing and USB addresses to `https://127.0.0.1:8444`, the Wi-Fi address to `https://<paired-host>:8443`, enter the provisioned fingerprint, then pair with the one-time code.
6. Release APK networking requires HTTPS and the paired certificate pin; normal hostname verification and redirect rejection remain enabled. Renewing the certificate or changing the LAN identity requires securely provisioning the new fingerprint and re-pairing.

For a local Wi-Fi network without Internet access, use the private LAN IP/name reachable from that Wi-Fi and do not enable cellular fallback. Android chooses a Wi-Fi `Network` and uses its network-specific DNS/socket factory; the app does not change the phone's Wi-Fi settings.

## App lifecycle and storage

The Capacitor app registers its connection plugin in `MainActivity`. Native app pause/resume events stop or reprobe transport lifecycle; Android back navigation uses React Router and falls back to Home. Full-sensor orientation supports both landscape-first layouts and portrait screens. Network status events trigger a single-flight connection check.

Pairing response tokens and the approved server URLs, identity, preference and fingerprint are encrypted together with AES-GCM in private app preferences using an Android Keystore key. Only status and telemetry reach React. No credentials are saved in `localStorage`. Unpair attempts server-side credential revocation on available paired routes, then removes local encrypted state and its Keystore key. When offline it reports that remote revocation was not verified; revoke the device when an authenticated route is available.

## Troubleshooting

- `adb devices -l` should show one unlocked, authorized physical phone in `device` state. `unauthorized` requires approving the prompt; `offline` usually requires reconnecting USB or restarting the Android debugging bridge manually.
- Check the selected mapping with `./scripts/check-usb.ps1`. A charge-only cable cannot carry ADB data.
- Use `./scripts/disconnect-usb.ps1` to remove only the DEVDECK-owned mapping. Rerun `connect-usb.ps1` after selecting a different phone.
- USB status is reported only after the Android request reaches loopback, the device token and stable server ID validate, and the Windows Agent confirms the selected physical tunnel.
- For Wi-Fi, check the stored paired address, Wi-Fi availability, private profile firewall rule, backend HTTPS status and certificate SAN/fingerprint. A network can be local without Internet access.
- `UNAUTHORIZED` requires pairing again or restoring/revoking the device credential. A certificate fingerprint or server identity mismatch must never be bypassed.
- If Android SDK/Gradle reports a missing platform, install SDK Platform 36 and Platform Tools in Android Studio, set `ANDROID_HOME`, then rerun the build.

## Phase 7 display and desk mode

Open **Settings → Appearance and device** for the theme, accent, density, font scale, reduced motion and telemetry rendering interval. Android defaults to landscape and can request portrait or follow rotation. Android may override orientation requests in split screen, desktop windows or on some large screens.

Desk mode keeps the Dashboard awake in the foreground and requests immersive bars. Swipe from an edge to reveal Android navigation. The app brightness override affects the DEVDECK window only. Idle dimming and Windows-offline dimming lower that window's brightness. The configured timeout releases the keep-awake flag and Android then applies its system timeout. The plugin clears window flags and brightness on pause. When the app returns to the foreground, the connection manager refreshes and the dashboard restarts its idle timing. Android controls screen wake, background execution and boot behavior.

To pin DEVDECK on a personal phone, enable **App pinning** or **Screen pinning** in Android security settings, open the recent apps view, tap the DEVDECK icon and choose **Pin**. The exact labels and unpin gesture vary by Android version or manufacturer. Prefer the device's option to require unlock credentials on unpin. Managed-device kiosk deployment is a separate advanced feature.

The launcher and native splash use the DEVDECK icon. Layout exports use Android's document picker without broad storage permissions. See [dashboard setup and physical checks](DASHBOARD.md).

## Production release

Production APKs use HTTPS for both routes. See the production guide for version 1.8, USB-only pairing and APK signing. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

The RC stops telemetry when the dashboard becomes hidden and rejects stale subscription callbacks. It preserves the existing signed upgrade relationship and release TLS constraints. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).
