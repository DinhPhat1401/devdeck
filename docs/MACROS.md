# Macro engine and workspaces

## Run a macro

Use **Macros** to create and edit a sequence, then select **Run**. Choose approved application and process IDs from the local catalogs. Display and audio session actions use the opaque IDs returned by the existing display and session endpoints. Audio session IDs can change after a session ends. Use **Coding Workspace** for workspace profiles, managed development processes and the latest requested service health check.

The client sends a UUID in the Idempotency-Key header. A 202 acknowledgement contains an execution with that same UUID. If the acknowledgement is lost, the client checks that ID and does not submit again. The active route generation scopes status reads so a result from the old route cannot replace progress on the current route. Progress uses REST polling and the existing telemetry SSE connection remains independent. An offline client can still view the last observed status while the server continues.

## Local configuration

Use a single backend instance per state directory. Store local configuration under the Windows user's .devdeck directory and restart Spring after editing local workspace and process catalogs. The four paths can be overridden independently:

| Environment variable | Default file in .devdeck |
| --- | --- |
| DEVDECK_MACRO_STATE_FILE | macros-state.json |
| DEVDECK_WORKSPACES_FILE | workspaces.json |
| DEVDECK_PROCESSES_FILE | processes.json |
| DEVDECK_PROCESS_OWNERSHIP_FILE | process-ownership.json |

Workspace profiles and process definitions are empty until configured. Copy the [workspace example](./examples/workspaces.json) into the local directory and replace IDs with your app registry, monitor and process IDs. The examples cover Coding, Meeting and Entertainment. Create additional named profiles by adding validated entries to the local list. Remove steps for unavailable local mappings or use continueOnError for optional steps. The [process example](./examples/processes.json) illustrates a locally built Spring Boot JAR, launched with an absolute path to Java and fixed arguments. Replace the illustrative paths and port before use.

Process environment is restricted to basic Windows variables and the locally configured overrides. DEVDECK combines stdout and stderr and keeps up to 8192 characters per process. Output is returned to authenticated clients only when the operator enables exposeOutput. Enable it only for programs whose logs are safe to share with all paired devices. Health checks are explicit actions using an approved IPv4 loopback HTTP(S) endpoint with an explicit port, no proxy and no redirects. A 2xx response records HEALTHY.

On Windows, configure shutdownLine only for a program or wrapper that supports a documented stdin shutdown command. If Windows cannot signal normal termination and no shutdown line is configured, stop is refused. A plain Spring Boot JAR does not implement this stdin protocol by default. DEVDECK waits up to five seconds for confirmed exit and never kills by process name. Ownership is based on the live Process reference and start instant. After backend restart, uncertain process ownership blocks both start and stop for that profile. To recover, locally verify the previous program has exited, stop the backend, remove that ID from process-ownership.json, then restart the backend.

## Execution policy

One execution runs at a time. At most eight are active or waiting. Definitions contain up to 30 steps. The overall timeout begins when the run starts. Actions have 100–30000 ms timeouts, macros 100–300000 ms. Cancellation interrupts a running delay promptly and waits for other in-flight actions to finish or time out before preventing further steps. Cancellation does not undo completed actions. A timed-out action that might have changed device state ends in UNKNOWN.

The server retains up to 256 records. Completed records are eligible for eviction after 24 hours and are removed on acceptance of new requests. Capacity is rejected with 429 rather than dropping a protected request. Use a fresh UUID for each intended execution. Only the same authenticated device can inspect or cancel its executions. All paired devices can manage the shared macro catalog. A restart marks queued or running records UNKNOWN without replaying them.

Hardware values are checked through the existing Windows Agent. Dispatch-only operations are labeled SENT. A completed sequence can contain SENT steps whose external outcomes could not be confirmed.

## Physical validation

- Pair a phone over USB and verify that a short DELAY macro appears in history.
- Run a two-step macro on USB. Disconnect the cable mid-delay, reconnect over Wi-Fi, and confirm one execution ID, one application launch, and progress recovery. Restore USB and verify no duplicate launch.
- Disconnect both transports mid-run, wait, then reconnect and read its terminal state. Reboot Spring mid-run and verify UNKNOWN without replay.
- Test master/session volume, microphone, supported display brightness, media and installed G-Helper profiles against observed Windows state.
- Start an approved local process, verify bounded output and health, and test the configured graceful stop protocol. Restart the backend while the child is active and verify ownership is treated as unknown.

## Production release

Production state stays in the data root across controlled service restarts. Diagnostic probes do not execute macros. [Windows installation and security](PRODUCTION.md).

