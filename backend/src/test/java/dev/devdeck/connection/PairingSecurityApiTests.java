package dev.devdeck.connection;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"server.port=10000", "DEVDECK_OPERATOR_TOKEN=isolated-owner-fixture-credential-not-a-production-secret"})
@AutoConfigureMockMvc
class PairingSecurityApiTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PairingService pairing;
    @Autowired DeviceCredentialStore devices;
    @Autowired dev.devdeck.system.TelemetryEvents streams;
    @MockitoBean dev.devdeck.control.WindowsAgentClient agent;
    static final String OWNER = "Bearer isolated-owner-fixture-credential-not-a-production-secret";
    @DynamicPropertySource static void files(DynamicPropertyRegistry registry) throws Exception {
        Path root = Files.createTempDirectory("devdeck-pairing-v2-test-");
        for (String key : java.util.List.of("devices", "server-id", "pairing-state", "apps", "macro-state", "dashboard", "workspaces", "processes", "process-ownership", "lan-policy"))
            registry.add("devdeck." + key + "-file", () -> root.resolve(key + (key.equals("server-id") ? "" : ".json")).toString());
        registry.add("devdeck.device-token", () -> "");
    }
    private static org.springframework.test.web.servlet.request.RequestPostProcessor management() {
        return req -> { req.setLocalPort(10000); req.setLocalAddr("127.0.0.1"); req.setRemoteAddr("127.0.0.1"); return req; };
    }
    @Test void protocolRequiresOwnerApprovalAndTerminatesRevokedStreams() throws Exception {
        var invite = pairing.invite();
        var negotiation = mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json")
                .content(mapper.writeValueAsBytes(new PairingController.Begin(invite.sessionId(), invite.code(), "Isolated phone", PermissionProfile.FULL_CONTROL))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").doesNotExist()).andReturn();
        var request = mapper.readTree(negotiation.getResponse().getContentAsByteArray()).get("data");
        String id = request.get("requestId").asText(), ticket = request.get("ticket").asText();
        String claim = mapper.writeValueAsString(new PairingController.Claim(id, ticket));
        mvc.perform(post("/api/v1/pairing/claim").contentType("application/json").content(claim))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("PENDING")).andExpect(jsonPath("$.data.token").doesNotExist());
        mvc.perform(post("/api/v1/local/pairing/{id}/decision", id).with(management()).header("Authorization", OWNER)
                .contentType("application/json").content("{\"approve\":true,\"profile\":\"MONITOR_ONLY\"}"))
                .andExpect(status().isOk());
        var response = mvc.perform(post("/api/v1/pairing/claim").contentType("application/json").content(claim))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.profile").value("MONITOR_ONLY")).andReturn();
        var grant = mapper.readTree(response.getResponse().getContentAsByteArray()).get("data");
        String bearer = "Bearer " + grant.get("token").asText(), deviceId = grant.get("deviceId").asText();
        mvc.perform(post("/api/v1/pairing/claim").contentType("application/json").content(claim)).andExpect(status().isGone());
        mvc.perform(get("/api/v1/connection/status").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(put("/api/v1/audio/volume").header("Authorization", bearer).contentType("application/json").content("{\"volume\":30}"))
                .andExpect(status().isForbidden());
        var stream = mvc.perform(get("/api/v1/system/events").header("Authorization", bearer)).andExpect(request().asyncStarted()).andReturn();
        mvc.perform(post("/api/v1/local/devices/{id}/revoke", deviceId).with(management()).header("Authorization", OWNER)).andExpect(status().isOk());
        assertEquals(0, streams.connectedClients()); assertNull(stream.getAsyncResult(1000));
        mvc.perform(asyncDispatch(stream)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/connection/status").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/pairing/refresh").contentType("application/json").content(mapper.writeValueAsString(new PairingController.Refresh(deviceId, grant.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
    }
    @Test void allProfilesAreEnforcedAndNoneCanAdministerEvenOnUsbLoopback() throws Exception {
        for (var profile : PermissionProfile.values()) {
            var issued = devices.issue("Permission test", profile); String bearer = "Bearer " + issued.token();
            mvc.perform(get("/api/v1/connection/health").header("Authorization", bearer)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/apps").header("Authorization", bearer)).andExpect(profile == PermissionProfile.FULL_CONTROL ? status().isOk() : status().isForbidden());
            mvc.perform(get("/api/v1/audio").header("Authorization", bearer)).andExpect(profile == PermissionProfile.MONITOR_ONLY ? status().isForbidden() : status().isOk());
            mvc.perform(get("/api/v1/local/devices").with(management()).header("Authorization", bearer)).andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/local/pairing/open").with(req -> { management().postProcessRequest(req); req.setLocalPort(8444); req.setSecure(true); return req; }).header("Authorization", bearer)).andExpect(status().isForbidden());
            devices.revoke(issued.id());
        }
        mvc.perform(get("/api/v1/local/devices").with(req -> { management().postProcessRequest(req); req.setLocalPort(8444); req.setSecure(true); return req; }).header("Authorization", OWNER)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/local/devices").with(management()).header("Authorization", OWNER).header("Origin", "https://evil.invalid")).andExpect(status().isForbidden());
    }
    @Test void setupPathsRequireLocalOwnerAndApplicationWritesUseRevision() throws Exception {
        var issued = devices.issue("Controller", PermissionProfile.FULL_CONTROL);
        try {
            for (String path : java.util.List.of("applications", "applications/discover", "setup/capabilities")) {
                mvc.perform(get("/api/v1/local/" + path).with(management()).header("Authorization", "Bearer " + issued.token())).andExpect(status().isForbidden());
                mvc.perform(get("/api/v1/local/" + path).with(management()).header("Authorization", OWNER).header("Origin", "https://evil.invalid")).andExpect(status().isForbidden());
            }
            var response = mvc.perform(get("/api/v1/local/applications").with(management()).header("Authorization", OWNER)).andExpect(status().isOk()).andReturn();
            String revision = mapper.readTree(response.getResponse().getContentAsByteArray()).get("data").get("revision").asText();
            var body = mapper.createObjectNode(); body.put("revision",revision);
            var app = body.putObject("application"); app.put("id","portable-site"); app.put("name","Portable website"); app.put("icon","globe"); app.put("url","https://example.org"); app.putArray("arguments"); app.put("enabled",false);
            mvc.perform(put("/api/v1/local/applications").with(management()).header("Authorization", OWNER).contentType("application/json").content(mapper.writeValueAsBytes(body))).andExpect(status().isOk());
            mvc.perform(put("/api/v1/local/applications").with(management()).header("Authorization", OWNER).contentType("application/json").content(mapper.writeValueAsBytes(body))).andExpect(status().isConflict()).andExpect(jsonPath("$.success").value(false));
            mvc.perform(get("/api/v1/system/capability-registry").header("Authorization", "Bearer " + issued.token())).andExpect(status().isOk());
        } finally { devices.revoke(issued.id()); }
    }
    @Test void expiredTokensInvalidPayloadAndDisabledPairingFailConsistently() throws Exception {
        pairing.cancel();
        var body = new PairingController.Begin("00000000-0000-0000-0000-000000000000", "A".repeat(43), "Phone", PermissionProfile.MONITOR_ONLY);
        mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json").content(mapper.writeValueAsBytes(body))).andExpect(status().isGone());
        mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json").content("{\"pairingCode\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
        mvc.perform(post("/api/v1/pairing/exchange").contentType("application/json").content("x".repeat(65537)))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.httpStatus").value(413));
        var issued = devices.issue();
        devices.clock(Clock.offset(Clock.systemUTC(), Duration.ofMinutes(6)));
        try { mvc.perform(get("/api/v1/connection/health").header("Authorization", "Bearer " + issued.token())).andExpect(status().isUnauthorized()); }
        finally { devices.clock(Clock.systemUTC()); devices.revoke(issued.id()); }
    }
}
