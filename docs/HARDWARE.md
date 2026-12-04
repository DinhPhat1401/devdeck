# Current Phase11 source hardware verification

Resumed targeted fix: real internal WMI discovery now handles UInt32 INTERNAL without overflow; missing/unexpected technology types remain unknown. On the original laptop, a private patched-component overlay verified public API brightness68→67/readback67→restore68. An initial follow-up failure exposed omitted WMI output; explicit nonzero codes still reject and missing output only permits success when actual readback matches. Agent60 tests PASS. No audio, external brightness, G-Helper, microphone/media or unsafe controls repeated. Existing1.10.0-rc.1 installer/APKs/ZIP predate these fixes; other hardware/sensors/monitors are not certified by this one-panel test. See PHASE11_RESUME_REPORT.md and audit/phase11/resume/live-regression.json. No new release is approved.

---

# Phase 10 hardware independence

The ASUS K6502VU is a development/validation target, not a universal prerequisite. Optional ASUS performance integration first checks WMI manufacturer and stays UNKNOWN if detection fails, UNSUPPORTED on non-ASUS, or DISABLED_BY_CONFIGURATION until verified. Ordinary audio/display/media/app startup requires no G-Helper. No third-party utility/driver, EC write, power-plan change or automatic elevation is introduced.

GET /api/v1/system/capability-registry provides stable capability IDs with SUPPORTED, UNSUPPORTED, TEMPORARILY_UNAVAILABLE, PERMISSION_REQUIRED, DISABLED_BY_CONFIGURATION or UNKNOWN plus explanations/timestamps/hardware status. Missing sensors stay null; real zero remains available. Agent registry GET reads observations/shared sensor cache; explicit owner detection is single-flight/throttled. GPU AUTO does not claim reliable sleep state or enable broad polling. Access-denied sensors are distinguished when the provider supplies that evidence. No battery on desktops is normal.

The physical checklist in this file remains open for other CPUs/vendors, integrated-only/multiple GPUs, absent battery/sensors, one/multiple monitors, USB hubs, external audio and sleep/resume. Provider tests are not physical certification. See COMPATIBILITY.md and PHASE10_REPORT.md.

---

# Hardware compatibility

## Phase 9.1 sensor contract correction

LibreHardwareMonitorLib remains pinned to 0.9.6. GPU memory-used sensors of both `Data` and `SmallData` types are supported; their unchanged numeric readings carry `GiB` and `MiB` respectively, matching that release's binary units. Total/free capacity is not mislabeled as used memory. Sensor/hardware IDs preserve multiple-GPU identity. Adapter regressions run without querying or waking a GPU. Real VRAM/reference-tool comparison, fan/temperature accuracy, dGPU residency and hardware writes still require physical validation; no such verification is inferred from these tests.

Phase 5 targets the ASUS Vivobook Pro 15 OLED K6502VU, while keeping every control capability-based so docks, monitors and audio devices remain optional.

The backend reads host and baseline telemetry with OSHI and enriches each shared one-second sample with the latest authenticated Windows Agent sensor snapshot. The Agent uses LibreHardwareMonitorLib 0.9.6. Every reported reading carries an LHM sensor identifier, hardware ID/name/type, category, unit, nullable value, availability and UTC sample timestamp. Capability entries explain when a requested sensor class was not found or did not return a value. Multiple hardware devices and sensors per category are retained; missing readings are not synthesized.

CPU sensor polling is attempted in the Agent's interactive user session. GPU polling is **off by default** to avoid waking a sleeping discrete GPU. Set `DEVDECK_POLL_GPU_SENSORS=true` before starting the Agent to opt in; doing so may power up a discrete GPU. Mainboard/embedded-controller sensors (often needed for CPU fan RPM) are **off by default** because some require extra privileges or low-level drivers. Set `DEVDECK_POLL_MOTHERBOARD_SENSORS=true` to attempt them at the Agent's current privilege level. A denied sensor remains unavailable; DEVDECK never elevates the backend or Agent automatically. Temperature, GPU utilization/memory, fan RPM, clocks and power are available only when both the hardware/driver and LHM expose a real sensor.

Audio controls use Windows Core Audio. Master volume and mute read back the current default Multimedia playback endpoint. Per-application volume enumerates active sessions on that default endpoint and only accepts an opaque ID issued for a current session. Microphone mute uses the default Communications capture endpoint. Device changes appear on the next poll; stale sessions are rejected. No arbitrary application IDs, paths or commands are accepted.

Internal display brightness uses `WmiMonitorBrightness` and `WmiMonitorBrightnessMethods`; external displays use Windows QueryDisplayConfig plus the documented low-level monitor configuration DDC/CI APIs. The Agent filters out internal output technologies before enumerating physical monitor handles. External brightness is offered only when a connected monitor reports continuous VCP 0x10 and advertises that code in its DDC/CI capabilities string. Values are constrained to the configured `DEVDECK_MIN_BRIGHTNESS` floor (default 15), sent as VCP 0x10, and checked by reading the current value back. Read/write support varies by monitor, cable, USB-C adapter and dock; unsupported paths remain disabled. Some monitors do not fully implement MCCS and require physical validation. No custom fan curves, undervolting, overclocking or embedded-controller writes are implemented.

Media play/pause, next and previous send fixed Windows media-key inputs in the interactive session. The active player may ignore them, so the result is reported as sent and unconfirmed. ASUS profiles use only G-Helper's documented Ctrl+Shift+Alt+F16/F17/F18 shortcuts. Commands remain disabled unless G-Helper is installed and running in the current user session, the exact local version is explicitly verified through `DEVDECK_GHELPER_VERIFIED_VERSION`, and the default shortcut configuration is confirmed. DEVDECK never writes ASUS EC registers. The active profile is reported as unknown unless an independent reliable source becomes available. G-Helper was not installed in the development environment used for this implementation, so no profile command was sent.

## Manual Windows verification

1. Start the Agent from the signed-in desktop PowerShell session with a fresh `DEVDECK_AGENT_TOKEN`. Confirm it listens on 127.0.0.1:8765 and never session 0.
2. In Settings, authenticate with `DEVDECK_DEVICE_TOKEN`. In System Control, compare the default playback endpoint, master volume, mute, active per-application sessions and default microphone against Windows Sound Settings.
3. Change the default playback device and microphone. Confirm session lists refresh and stale IDs are rejected. Adjust an application volume and microphone mute; compare actual Windows state with the API response.
4. Check built-in panel brightness against Windows Settings. Connect each external monitor directly and through each USB-C hub/dock. Verify display names/topology, independent DDC/CI capability and brightness read-back. Unsupported monitors should remain disabled.
5. Confirm the safe brightness floor before testing. If a monitor or display path behaves unexpectedly, stop using external brightness control for that path and leave it unavailable.
6. For G-Helper, verify the installed file version and shortcut settings locally, restart G-Helper after configuration changes, set the exact verified version, then send one profile command and check the ASUS OSD/profile manually. A `sent` response is not mode confirmation.
7. Test play/pause and track navigation against multiple media players. Confirm command delivery separately from whether the active player acted on it.
8. Stop the Agent and verify controls report unavailability without optimistic success. Confirm the backend remains responsive.

## Phase 4 sensor validation

1. Start the Agent as the signed-in desktop user, without elevation. Query `/internal/hardware/sensors` with the Agent bearer token and confirm every reading has an identifier, category, unit, availability and timestamp.
2. Compare CPU temperatures with a trusted local monitor. Keep GPU polling disabled first and verify the discrete GPU stays asleep when idle. Only then opt in to `DEVDECK_POLL_GPU_SENSORS=true`, compare each detected GPU sensor, and re-check idle/sleep behavior.
3. If fan or board sensors are needed, opt in to `DEVDECK_POLL_MOTHERBOARD_SENSORS=true` at normal user privilege. A denied read must remain unavailable; do not run the backend as administrator. Verify stability across sleep/resume and docking.
4. Keep the dashboard open over SSE, disconnect/reconnect Wi-Fi or restart the backend, and confirm it resynchronizes to a fresh snapshot. Stop the Agent and confirm OSHI readings remain available while Agent sensor categories become unavailable.

## Phase 5 physical hardware validation checklist

- [ ] Check the internal panel and each external monitor for independent capability detection; unsupported DDC/CI stays disabled.
- [ ] Hot-plug monitors through HDMI, USB-C, each USB hub/dock and any MST path; check identity/topology refresh, DDC reads and brightness read-back.
- [ ] Switch among built-in speakers, USB headset, USB DAC and Bluetooth playback; confirm default endpoint, per-app session volume and microphone state follow device changes.
- [ ] Validate microphone mute and media keys against the active interactive session and multiple supported applications.
- [ ] Confirm the installed G-Helper version, running state and default hotkey configuration before testing Silent/Balanced/Turbo. Check the laptop's OSD/profile separately; a sent hotkey is not proof of a changed profile.
- [ ] Test sleep/resume with Agent, backend and SSE dashboard running; confirm sensors refresh, streams reconnect, audio/display capabilities recover and the discrete GPU remains asleep with GPU polling disabled.

## Phase 5.5 physical Android and transport validation

The following checks have not been run against a physical Android handset or private LAN. Run with DEVDECK debug build and release HTTPS configuration as appropriate. Do not claim a transport based only on charging or network association.

1. [ ] Connect Android using a known USB data cable, unlock the phone and approve USB debugging. Confirm exactly the selected phone appears as authorized.
2. [ ] Disable Wi-Fi on the phone and confirm pairing, authenticated API requests and telemetry work over USB Reverse.
3. [ ] Enable Wi-Fi while USB remains connected and confirm `AUTO_USB_FIRST` keeps USB active.
4. [ ] Unplug USB and confirm commands are suspended during transition, then the same paired server becomes active on Wi-Fi and a fresh telemetry snapshot arrives.
5. [ ] Reconnect USB and confirm USB restores only after three successful probes to the same server identity; verify the previous SSE stream stops.
6. [ ] Use a charge-only cable and confirm it is not reported as a USB tunnel.
7. [ ] Revoke Android USB debugging authorization and confirm the Agent reports unauthorized without selecting another device.
8. [ ] Disconnect both Wi-Fi and USB and confirm Offline, stale telemetry, disabled controls and bounded reconnect attempts.
9. [ ] Restart the backend and confirm automatic recovery; a previously ambiguous launch/media action must not be replayed.
10. [ ] Put Windows to sleep and resume. Confirm the saved tunnel is re-established and telemetry/control state refreshes.
11. [ ] Connect to a private Wi-Fi network without Internet access and confirm the paired local HTTPS route works without cellular fallback.
12. [ ] Present an invalid certificate fingerprint, wrong hostname or different server ID and confirm authentication is refused.
13. [ ] Trigger a transport change during an application launch or media action. Verify one side effect at most and keep unconfirmed outcomes unknown.
14. [ ] Measure request RTT on USB and Wi-Fi; compare UI values with local observation and note failover/restore times.
15. [ ] Revoke/unpair while online and confirm the token stops working. Repeat offline and confirm UI warns that remote revocation was not confirmed, then revoke it when connectivity returns.

## Production release

Production runs the worker in the Windows desktop session with the same hardware capability gates. Benchmarking does not dispatch hardware actions. [Windows installation and security](PRODUCTION.md).


## Phase 8.5

GPU AUTO is conservative because a low-impact enumeration method was not verified. Physically test battery transitions and dGPU sleep on the ASUS laptop before release. See [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) and [DIAGNOSTICS.md](DIAGNOSTICS.md).

## Physical RC checklist

Validate Windows restart and the optional interactive logon task; tray start, stop, restart, pairing and exit; installer upgrades and rollback. On the paired phone, test USB with Wi-Fi disabled, Wi-Fi without USB, switch and restore the preferred USB route, a charge-only cable, unauthorized ADB and Android foreground/background. Check sleep/resume, multiple monitors, a USB hub, external sound and microphone, and dispatched macros during loss of the client connection. Check CPU/RAM, temperatures and fan readings where supported, G-Helper capability, battery-mode downgrade and discrete GPU residency using a separately verified measurement. Record actual observations with the release build and power state.
