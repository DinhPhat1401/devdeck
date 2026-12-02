package dev.devdeck.apps;

import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DeviceApiTests {
    static final String token = UUID.randomUUID().toString();
    static final String bearer = "Bearer " + token;
    static final String pairingCode = "test-pairing-code-0123456789abcdef";
    @Autowired MockMvc mvc;
    @MockitoBean AppLauncher launcher;
    @MockitoBean dev.devdeck.control.WindowsAgentClient agent;
    @Autowired dev.devdeck.system.TelemetryEvents telemetryEvents;

    @Test void sensitiveEndpointsDefaultDenyWithoutValidDeviceCredentials() throws Exception {
        for (var path : java.util.List.of("system/info", "system/metrics", "system/events", "system/diagnostics",
                "apps", "audio", "audio/sessions", "displays", "microphone", "performance", "media",
                "controls/capabilities", "macros", "workspaces", "processes", "executions", "dashboard", "pairing/devices")) {
            mvc.perform(get("/api/v1/" + path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.success").value(false));
            mvc.perform(get("/api/v1/" + path).header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized());
        }
        for (var path : java.util.List.of("apps/editor/launch", "macros/test/execute", "processes/test/start", "pairing/devices/test/revoke"))
            mvc.perform(post("/api/v1/" + path)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/audio/volume").contentType("application/json").content("{\"volume\":50}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/displays/test/brightness").contentType("application/json").content("{\"brightness\":50}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/system/events").requestAttr(
                        dev.devdeck.system.TelemetryEvents.AUTHENTICATED_STREAM_ATTRIBUTE, true))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/system/events").with(req -> { req.setDispatcherType(jakarta.servlet.DispatcherType.ASYNC); return req; }))
                .andExpect(status().is4xxClientError());
    }

    @Test void actualAuthenticatedSseUsesFlatMetricsAndCleansUp() throws Exception {
        for (int i = 0; i < 50; i++) {
            var metrics = mvc.perform(get("/api/v1/system/metrics").header("Authorization", bearer)).andReturn();
            if (metrics.getResponse().getStatus() == 200) break;
            Thread.sleep(100);
        }
        var result = mvc.perform(get("/api/v1/system/events").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(request().asyncStarted()).andReturn();
        try {
            String wire = result.getResponse().getContentAsString();
            org.junit.jupiter.api.Assertions.assertTrue(wire.contains("event:telemetry"), wire);
            String payload = wire.substring(wire.indexOf("data:") + 5).trim();
            var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload);
            org.junit.jupiter.api.Assertions.assertTrue(json.hasNonNull("sampledAt"));
            org.junit.jupiter.api.Assertions.assertTrue(json.has("cpuPercent"));
            org.junit.jupiter.api.Assertions.assertFalse(json.has("metrics"));
        } finally { telemetryEvents.revoke(new dev.devdeck.connection.DeviceCredentialStore.DeviceRevoked("legacy")); }
        mvc.perform(asyncDispatch(result)).andExpect(status().isOk());
    }

    @Test void controlsValidateDeviceRequestsAndHandleMissingAgent() throws Exception {
        mvc.perform(put("/api/v1/audio/mute").contentType("application/json").content("{\"muted\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/audio/volume").header("Authorization", bearer).contentType("application/json").content("{\"volume\":101}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.when(agent.audio()).thenThrow(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        mvc.perform(get("/api/v1/audio").header("Authorization", bearer)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false));
        mvc.perform(put("/api/v1/audio/sessions/NOT-AN-ID/volume").header("Authorization", bearer)
                        .contentType("application/json").content("{\"volume\":20}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/performance/profile").header("Authorization", bearer)
                        .contentType("application/json").content("{\"profile\":\"overclock\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/media/unknown").header("Authorization", bearer))
                .andExpect(status().isBadRequest());
    }

    @Test void exposesCapabilityGatedControlsAndUnconfirmedActions() throws Exception {
        var capability = new dev.devdeck.control.WindowsAgentClient.Capability(true, null, java.time.Instant.now());
        when(agent.audioSessions()).thenReturn(new dev.devdeck.control.WindowsAgentClient.AudioSessions(capability, "device",
                java.util.List.of(new dev.devdeck.control.WindowsAgentClient.AudioSession("ABCDEF0123456789ABCDEF01", 42, "editor", "Editor", 45, false))));
        when(agent.microphone()).thenReturn(new dev.devdeck.control.WindowsAgentClient.Microphone(capability,
                new dev.devdeck.control.WindowsAgentClient.Playback("mic", "Microphone"), false));
        when(agent.performance()).thenReturn(new dev.devdeck.control.WindowsAgentClient.Performance(capability, "1.0.0", null,
                java.util.List.of("silent", "balanced", "turbo")));
        when(agent.media()).thenReturn(new dev.devdeck.control.WindowsAgentClient.MediaState(capability));
        when(agent.profile(new dev.devdeck.control.WindowsAgentClient.Profile("silent"))).thenReturn(
                new dev.devdeck.control.WindowsAgentClient.ProfileResult("silent", "sent", false, null, "1.0.0", "Sent; unconfirmed"));
        when(agent.mediaCommand("next")).thenReturn(new dev.devdeck.control.WindowsAgentClient.MediaResult("next", "sent", false, "Player response unconfirmed"));
        mvc.perform(get("/api/v1/audio/sessions").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessions[0].volume").value(45));
        mvc.perform(get("/api/v1/microphone").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.capability.available").value(true));
        mvc.perform(get("/api/v1/performance").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeProfile").doesNotExist());
        mvc.perform(post("/api/v1/performance/profile").header("Authorization", bearer)
                        .contentType("application/json").content("{\"profile\":\"silent\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("sent"))
                .andExpect(jsonPath("$.data.confirmed").value(false));
        mvc.perform(post("/api/v1/media/next").header("Authorization", bearer)
                        .header("Idempotency-Key", UUID.randomUUID().toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.confirmed").value(false));
    }

    @Test void exposesAgentAudioAndBrightnessState() throws Exception {
        when(agent.audio()).thenReturn(new dev.devdeck.control.WindowsAgentClient.Audio(
                java.util.List.of(new dev.devdeck.control.WindowsAgentClient.Playback("id", "Speakers")),
                "id", 42, false));
        mvc.perform(get("/api/v1/audio").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.volume").value(42))
                .andExpect(jsonPath("$.data.devices[0].name").value("Speakers"));
        when(agent.displays()).thenReturn(new dev.devdeck.control.WindowsAgentClient.Panel[]{
                new dev.devdeck.control.WindowsAgentClient.Panel("0123456789ABCDEF01234567", 55, true, 15)});
        mvc.perform(get("/api/v1/displays").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].brightness").value(55));
        mvc.perform(put("/api/v1/audio/mute").header("Authorization", bearer)
                        .contentType("application/json").content("{\"muted\":true}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/displays/0123456789ABCDEF01234567/brightness")
                        .header("Authorization", bearer).contentType("application/json").content("{\"brightness\":63}"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(agent).mute(new dev.devdeck.control.WindowsAgentClient.Mute(true));
        org.mockito.Mockito.verify(agent).brightness("0123456789ABCDEF01234567",
                new dev.devdeck.control.WindowsAgentClient.Brightness(63));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        var file = Files.createTempFile("devdeck-registry-", ".json");
        Files.writeString(file, """
                [{"id":"site","name":"Site","icon":"globe","url":"https://example.org","enabled":true},
                 {"id":"off","name":"Off","icon":"globe","url":"https://example.org","enabled":false}]
                """);
        registry.add("devdeck.apps-file", file::toString);
        registry.add("devdeck.device-token", () -> token);
        var stateDir = Files.createTempDirectory("devdeck-device-test-");
        registry.add("devdeck.devices-file", () -> stateDir.resolve("paired-devices.json").toString());
        registry.add("devdeck.server-id-file", () -> stateDir.resolve("server-id").toString());
        registry.add("devdeck.pairing-state-file", () -> stateDir.resolve("pairing-state").toString());
        registry.add("devdeck.pairing-code", () -> pairingCode);
        registry.add("devdeck.macro-state-file", () -> stateDir.resolve("macro-state.json").toString());
        registry.add("devdeck.dashboard-file", () -> stateDir.resolve("dashboard.json").toString());
        registry.add("devdeck.workspaces-file", () -> stateDir.resolve("workspaces.json").toString());
        registry.add("devdeck.processes-file", () -> stateDir.resolve("processes.json").toString());
        registry.add("devdeck.process-ownership-file", () -> stateDir.resolve("ownership.json").toString());
    }

    @Test void macrosRequireAuthenticationAndReuseAcceptedExecutionId() throws Exception {
        mvc.perform(get("/api/v1/macros")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/executions")).andExpect(status().isUnauthorized());
        var body = """
                {"id":"sample","name":"Sample","timeoutMs":5000,"steps":[
                  {"id":"wait","type":"DELAY","parameters":{"milliseconds":20},"timeoutMs":1000,"continueOnError":false}]}
                """;
        mvc.perform(post("/api/v1/macros").header("Authorization", bearer).contentType("application/json")
                .content(body)).andExpect(status().isCreated());
        var key = UUID.randomUUID();
        for (int i = 0; i < 2; i++)
            mvc.perform(post("/api/v1/macros/sample/execute").header("Authorization", bearer).header("Idempotency-Key", key))
                    .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.id").value(key.toString()));
        mvc.perform(get("/api/v1/executions/{id}", key).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(key.toString()));
        mvc.perform(get("/api/v1/executions").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(delete("/api/v1/macros/sample").header("Authorization", bearer)).andExpect(status().isOk());
    }

    @Test void dashboardRequiresAuthenticationAndPersistsTheLayout() throws Exception {
        mvc.perform(get("/api/v1/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/dashboard").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        var read = mvc.perform(get("/api/v1/dashboard").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(0)).andReturn();
        var layout = new com.fasterxml.jackson.databind.ObjectMapper().readTree(read.getResponse().getContentAsString()).get("data");
        mvc.perform(put("/api/v1/dashboard").header("Authorization", bearer).contentType("application/json").content(layout.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(1));
        mvc.perform(put("/api/v1/dashboard").header("Authorization", bearer).contentType("application/json").content(layout.toString()))
                .andExpect(status().isConflict());
    }

    @Test void diagnosticAcknowledgementRequiresAuthAndOrigin() throws Exception {
        mvc.perform(post("/api/v1/connection/ack")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/connection/ack").header("Authorization", bearer).header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/connection/ack").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("accepted"));
        mvc.perform(post("/api/v1/local/pair").header("Authorization", bearer))
                .andExpect(status().isForbidden());
    }

    @Test void rejectsAnonymousRequestsAndWrongToken() throws Exception {
        for (String path : new String[]{"system/info", "system/metrics", "system/capabilities", "system/events", "apps",
                "audio/sessions", "microphone", "performance", "media", "controls/capabilities"})
            mvc.perform(get("/api/v1/" + path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.httpStatus").value(401));
        mvc.perform(post("/api/v1/apps/site/launch").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test void listsOnlyPublicFieldsAndDispatchesRegisteredTarget() throws Exception {
        mvc.perform(get("/api/v1/apps").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value("site")).andExpect(jsonPath("$.data[0].url").doesNotExist())
                .andExpect(jsonPath("$.data[0].arguments").doesNotExist());
        var commandId = UUID.randomUUID();
        mvc.perform(post("/api/v1/apps/site/launch").header("Authorization", bearer)
                        .header("Idempotency-Key", commandId.toString())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/apps/site/launch").header("Authorization", bearer)
                        .header("Idempotency-Key", commandId.toString())).andExpect(status().isOk());
        verify(launcher).launch(argThat(app -> app.id().equals("site")));
        mvc.perform(get("/api/v1/commands/{id}?operation=app.launch", commandId).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("completed"));
    }

    @Test void servesPublishedSystemSnapshot() throws Exception {
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() ->
                mvc.perform(get("/api/v1/system/metrics").header("Authorization", bearer))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.data.sampledAt").isString())
                        .andExpect(jsonPath("$.data.cpuPercent.status").isString())
                        .andExpect(jsonPath("$.data.hardwareSensors.status").value("available"))
                        .andExpect(jsonPath("$.data.hardwareSensors.value.capabilities.cpuTemperature.status").isString()));
        mvc.perform(get("/api/v1/system/info").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.hostname.status").isString());
        mvc.perform(get("/api/v1/system/capabilities").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.batteries").isString());
    }

    @Test void rejectsUnknownDisabledAndInvalidInputs() throws Exception {
        for (var entry : java.util.Map.of("missing", 404, "off", 403, "BAD!", 400).entrySet())
            mvc.perform(post("/api/v1/apps/{id}/launch", entry.getKey()).header("Authorization", bearer)
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().is(entry.getValue())).andExpect(jsonPath("$.httpStatus").value(entry.getValue()))
                    .andExpect(jsonPath("$.success").value(false));
        mvc.perform(post("/api/v1/apps/site/launch").content("{}").header("Authorization", bearer)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/apps/site/launch?arguments=x").header("Authorization", bearer)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(launcher);
    }

    @Test void pairingIsSingleUseAndDeviceCredentialsCanBeRevoked() throws Exception {
        var response = mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json")
                        .content("{\"pairingCode\":\"" + pairingCode + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.serverId").isString())
                .andExpect(jsonPath("$.data.deviceId").isString()).andReturn();
        var json = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(response.getResponse().getContentAsString()).get("data");
        var deviceId = json.get("deviceId").asText();
        var pairedBearer = "Bearer " + json.get("token").asText();
        mvc.perform(get("/api/v1/connection/status").header("Authorization", pairedBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.authenticated").value(true))
                .andExpect(jsonPath("$.data.transport").value("LOOPBACK"));
        var stream = mvc.perform(get("/api/v1/system/events").header("Authorization", pairedBearer))
                .andExpect(request().asyncStarted()).andReturn();
        org.junit.jupiter.api.Assertions.assertTrue(telemetryEvents.connectedClients() > 0);
        mvc.perform(post("/api/v1/pairing/devices/{id}/revoke", deviceId).header("Authorization", pairedBearer))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(0, telemetryEvents.connectedClients());
        org.junit.jupiter.api.Assertions.assertNull(stream.getAsyncResult(1000)); // complete() resolves async with null.
        mvc.perform(asyncDispatch(stream)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/system/events").header("Authorization", pairedBearer)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/connection/status").header("Authorization", pairedBearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json")
                        .content("{\"pairingCode\":\"" + pairingCode + "\"}"))
                .andExpect(status().isGone());
    }
}
