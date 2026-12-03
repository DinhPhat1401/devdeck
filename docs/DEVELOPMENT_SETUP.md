# Development setup

Use Windows11x64, PowerShell7.4+, Java21, Maven3.9.x, Node24LTS/npm and .NET10SDK. Android additionally needs SDK36, build tools/Platform Tools and valid local SDK configuration. Wrapper: Gradle8.14.3, AGP8.13.0, Kotlin2.2.20. Playwright uses installed Edge. These are developer tools, not ordinary-user requirements.

Read AGENTS.md. Run `./scripts/setup.ps1`, then `./scripts/dev.ps1`. Development listeners: frontend5173, backend10000, Agent8765, all loopback. Production setup uses `setup.ps1 -Production` and the native tray/supervisor, independent USB TLS8444 and opt-in private LAN TLS8443. Never relax production trust/origin/owner boundaries for development.

Verification:

- Maven `-ntp -f backend/pom.xml clean verify`.
- `dotnet test windows-agent/DevDeck.slnx -c Release --artifacts-path .tools/agent-tests -m:1`; build the actual WinForms tray separately because test projects do not replace that build.
- `npm.cmd --prefix frontend ci`, `run lint`, `test`, `run build`, `run e2e -- --workers=1`.
- `scripts/tests/lifecycle.tests.ps1`, `identity.tests.ps1`, `migration.tests.ps1`, `uninstall.tests.ps1` use isolated profiles/mocks, not real startup changes.
- `./scripts/build-android.ps1`: Vite, `npx --no-install cap sync android`, debug/release JVM tests, debug/test APK and unsigned release APK. No release server.url.
- `./scripts/build.ps1`; installer via `build-installer.ps1 -ReleaseDirectory <verified-stage> -IsccPath <official-compiler>`.

Restricted Mockito environments may need a matching Mockito javaagent and `-DforkCount=0`. Resolve paths from the local Maven cache; do not copy a personal absolute home path. Local HTTP/process tests may need sandbox allowance while retaining ordinary Windows user privileges. Record sandbox failures separately.

Never auto-select Android devices. Obtain authorization for the exact physical device, install with `-r`, retain real data and use isolated Keystore aliases/Host identities/ports. Remaining physical matrix requires appropriate separate PCs, networks, old Android devices and disposable VMs; mocks do not certify them.

For a release source snapshot, run `./scripts/prepare-release-source.ps1 -Destination <workspace>/.tools/<new-empty-directory>`. It copies tracked and nonignored working source, rejects sensitive paths/reparse points, excludes caches/private/generated evidence and writes SOURCE_MANIFEST.json. Build from that fresh directory. Ordinary runtime does not require Git.
