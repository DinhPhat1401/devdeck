# Custom dashboard

Open **Dashboard** to view a board. Use **Workspace layout** and **Dashboard page** to select a board. The usual Overview, monitor, launcher, macros and workspace pages remain available.

Select **Edit layout** to add, move, resize, duplicate, configure or remove widgets. Drag from a widget's handle, use the keyboard drag controls, or tap the move arrows. Width and height snap to grid cells. Narrow viewports reduce visible column spans without changing the saved sizes. Widget actions are inactive while editing. **Cancel editing** discards changes. **Reset layout** replaces the draft with the default board. Reset, import and all edits take effect for shared users after **Save layout**.

Widget settings support a title, icon, accent, size and a source ID where applicable. Refresh controls affect local rendering, clocks or read queries according to the widget; they do not change system telemetry sampling. Leave a sensor source blank to use a supported matching sensor, or use a sensor ID from system metrics to pin that widget to a device. Use registered IDs for application, website, macro and process widgets. A workspace widget can show all configured profiles or one approved profile. The renderer cannot dispatch commands from imported JSON alone. It uses authenticated APIs and disables controls when the paired computer is unavailable.

## Storage and API

Spring stores the shared layout in the Windows user's .devdeck/dashboard.json by default. Set DEVDECK_DASHBOARD_FILE to use another local path. The API uses authenticated GET and PUT /api/v1/dashboard, standard response envelopes and optimistic revision checks. Saving a stale revision returns 409. Refresh the current layout before replacing it. A version 1 layout missing cell dimensions migrates to version 2 with one-cell defaults. Later saves atomically replace the JSON. The service allows eight workspace layouts with up to eight pages each, 24 widgets per page and 256 overall. A single Spring instance owns each dashboard file.

The Android and browser clients cache the last validated layout for offline viewing and store the selected workspace/page locally. On Android the cache is scoped to the paired server ID. A first-time offline launch has a bundled default. The cache contains layout definitions, not credentials. Theme and display settings are device local. Authenticated server data and fresh hardware readings remain unavailable while offline. The last received telemetry value is labeled stale when the connection is lost.

The edit toolbar accepts versioned JSON files up to 64 KiB. The export button uses the browser download flow or Android's document picker. Imports open as drafts and require a separate authenticated save. The file contains only layout metadata and approved ID references.

## Validation on a phone

1. Open Dashboard in USB mode. Add a widget, drag it, resize it, and save. Reload and verify the page and grid are restored.
2. Rotate repeatedly in Follow rotation mode, then test the fixed Landscape and Portrait options in Settings. Verify edge swipes reveal Android system bars and back navigation returns to the previous app page.
3. Switch to OLED black. Verify idle dimming, offline dimming and timeout handoff. Background and reopen the app while it is dimmed. Verify touch restores brightness and OS sleep policy resumes after leaving the app.
4. Export and import through the Android document picker. Reject an invalid export and confirm neither import nor preview runs a command.
5. Start a macro, disconnect USB to switch to Wi-Fi, then restore USB. Verify the same macro execution and dashboard selection. Verify the connection indicator and real round-trip time.

## Production release

The production browser dashboard can be served entirely by Spring. Android continues to bundle its own assets. [Windows installation and security](PRODUCTION.md).

