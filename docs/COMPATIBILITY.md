# Compatibility — evidence dated 2026-12-03

VERIFIED means the stated scenario was exercised, not every platform feature. EXPECTED COMPATIBLE has architectural/runtime evidence without physical execution. PARTIALLY SUPPORTED has specific limits. UNSUPPORTED is outside this candidate. NOT TESTED lacks a suitable authorized environment. Mock tests never certify a physical brand.

| Target/scenario | Status | Evidence and limits |
| --- | --- | --- |
| Windows11 x64 development ASUS K6502VU | PARTIALLY SUPPORTED | Real builds and isolated identity/TLS/backend/Agent/USB tests; complete hardware/GUI matrix open. |
| Other Windows11 x64 laptops/desktops | EXPECTED COMPATIBLE | Windows providers/capability fallback; no second PC available. |
| Dell/HP/Lenovo/Acer/non-ASUS provider identities | VERIFIED (mocks only) | Tests suppress ASUS commands without G-Helper; no physical brand certification. |
| No G-Helper / unknown manufacturer | EXPECTED COMPATIBLE | Ordinary startup independent; unknown manufacturer stays unknown. |
| Integrated-only / AMD / multiple GPUs | NOT TESTED | No CPU/GPU brand prerequisite; sensor support depends on hardware/driver. |
| No battery / fan / temperature sensor | EXPECTED COMPATIBLE | Null/status and zero-versus-missing tests; no matching second physical system. |
| Multiple monitors / hubs / external audio | NOT TESTED for full Phase10 matrix | Existing providers retained; physical checklist open. |
| Windows ARM64/x86 / Windows below11 / other OS Host | UNSUPPORTED by installer candidate | win-x64 native controls; no emulation claim. |
| Xiaomi 2109119DG Android14/API34 | VERIFIED (isolated tests) | Retained-data install; six instrumentation checks including Keystore replacement and real TLS/approval/rotation/revocation; selected tunnel restore. Camera/human GUI not certified. |
| Android API24–33 / API35–36 / tablets / old phones | NOT TESTED physically | APK SDK declaration does not prove compatibility. |
| Android below API24 | UNSUPPORTED | APK minSdk24. |
| WebView below111 / unknown version | UNSUPPORTED dashboard baseline | Local update guidance; saved pairing unchanged. |
| WebView111+ on suitable Android | EXPECTED COMPATIBLE | Tailwind4 CSS baseline and pinned JS target; per-device execution still required. |
| 640×360 / 800×360 / 360×640 browser UI | VERIFIED | Edge touch Playwright suite including initial setup redirect. |
| Independent Host profiles | VERIFIED (isolated profiles) | Different UUID/SPKI/secrets; same-key renewal, DACL and migration preservation. Not two physical PCs. |
| Real Wi-Fi-only / DHCP / Internet-free LAN / failover | NOT TESTED in Phase10 | Preserve TLS/Wi-Fi binding; actual network matrix open. |
| Installer GUI / upgrade / destructive uninstall / logon / sleep | NOT TESTED | Build/script tests do not replace disposable-VM/user-session validation. |

## Actual Android toolchain

Capacitor core/Android8.6.3, app plugin8.1.2, Kotlin2.2.20, AGP8.13.0, Gradle wrapper8.14.3, Java21; compile/target36, minimum24. OkHttp4.12 HTTP/SSE, Android Keystore AES-GCM, NSD and Wi-Fi network binding. Stable applicationId `com.devdeck.app`. No app-owned JNI code is introduced. Inspect merged APK native assets before claiming ABI coverage: Java/Kotlin/JS ABI independence is not physical architecture certification.

Declared app permissions are Internet/network state. The actual release merged manifest adds CAMERA for explicit QR scanning and the app-scoped signature receiver permission. No scan vibration/wake-lock permission is present in that merged output. No root, contacts, SMS, broad storage, wireless debugging or location collection is requested. Display overrides are Activity-foreground scoped.

Authoritative constraints: [Capacitor v8 Android](https://capacitorjs.com/docs/v8/android), [Tailwind4](https://tailwindcss.com/docs/compatibility), [WebViewCompat](https://developer.android.com/reference/androidx/webkit/WebViewCompat), [.NET Windows support](https://learn.microsoft.com/dotnet/core/install/windows). Do not substitute unversioned Capacitor requirements for v8. The runtime's support policy is broader than this product's candidate validation.

The guarded data-removal script passed isolated workspace tests for explicit confirmation, active-lease rejection, reparse-point rejection before deletion and preservation of unrelated sibling data. This does not verify the real installer GUI or deletion of a real user profile.
