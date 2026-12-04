# UI language

DEVDECK offers English and Vietnamese. English remains the default for installations without a saved preference. Unsupported or unreadable preferences fall back to English. There is no server-language negotiation or credential migration.

## Choose a language

- Dashboard / Android: open Settings, then Appearance and device → Language / Ngôn ngữ. The same bilingual selector is available in Connection before pairing.
- Windows Host: use Language / Ngôn ngữ in Host Overview, the first-run selector, or the Tray language submenu.
- Choose Tiếng Việt or English. Existing screens update without restarting the Host, native Activity, connection manager or telemetry stream. Unsaved input is retained.

Browser/Android store only `en` or `vi` in the nonsecret `devdeck-language-v1` preference. Windows stores a bounded `ui-language.json` in the current Host data profile, using same-directory temporary writes and atomic replacement. Failed Windows persistence leaves the selection active for the session and displays a warning; it does not claim that saving succeeded. Other configuration, roles and credentials are untouched.

If browser storage is blocked, the current session still changes language; reload may return to English. Browser UI does not claim that persistence succeeded.

## Translation policy

Keep CPU, GPU, RAM, USB, Wi-Fi, API, TLS, SPKI, QR, token, Macro, Widget, Dashboard, Host, Agent, Controller, Profile, Workspace and diagnostic units/identifiers recognizable. Translate navigation, instructions, buttons and ordinary status text. User-defined app/macro/workspace/page/widget names, executable paths, device names, profile/action IDs and API payloads are never translated. Imported layouts are not rewritten on a language change.

Raw provider diagnostics, runtime dependency reports and protocol enums may remain in their original technical form for accuracy. Operating-system permission/file dialogs and platform QR-scanner UI follow the OS language; DEVDECK does not override system locale or security dialogs.

## Implementation

`shared/localization/vi.json` is the shared bundled catalog. English source strings are fallback keys. Template values are inserted without recursive translation; preserve every numbered placeholder. No network translation service, extra runtime dependency or remote locale download is used.

React `useT` subscribes only to language preference. Language does not enter query keys, transport generation, command payloads or session credentials. Components remain mounted. Editable values are not passed through the translator.

Windows `DeckForm` binds UI labels/button captions and accessible metadata to their English source. Text-box values, list data and combo-box role values are excluded. Tray callbacks retain the original command IDs. Form/menu subscriptions are removed on disposal. Exact template matching localizes cached status strings without changing their values.

The Vite dev allowlist includes only the frontend and shared catalog directory, retaining default deny rules; it does not expose the repository or runtime-data directories. See [official Vite server filesystem documentation](https://vite.dev/config/server-options#server-fs-allow). Production assets are bundled as before.

## Verification

Run frontend lint/unit/E2E/build through existing commands. `audit/phase11/localization/check-catalog.cjs` checks static UI keys against the catalog and explicit technical terms. `verify-dev.cjs` checks shared-catalog access and denial of an unrelated harmless runtime fixture.

Windows-only QA: build `audit/phase11/ui-preview/UiPreview.csproj`, then run `UiPreview.dll --verify-languages <isolated-fixture>` and `--verify <separate-fixture>`. Do not point QA at a real data profile. Tests cover live window translation, templates, persistence/recovery, accessibility and unchanged sensitive fields/role values.

Actual build and candidate results: LOCALIZATION_REPORT.md. Physical Android/installer/system-dialog coverage is separate from automated tests.
