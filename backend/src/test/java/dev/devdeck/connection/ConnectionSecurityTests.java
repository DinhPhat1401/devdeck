package dev.devdeck.connection;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

class ConnectionSecurityTests {
    @TempDir Path temp;

    @Test void slowRevocationCleanupCannotBlockUnrelatedAuthentication() throws Exception {
        var cleanupEntered = new java.util.concurrent.CountDownLatch(1);
        var finishCleanup = new java.util.concurrent.CountDownLatch(1);
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(),
                temp.resolve("slow-cleanup.json").toString(), "", event -> {
                    cleanupEntered.countDown();
                    try { assertTrue(finishCleanup.await(3, java.util.concurrent.TimeUnit.SECONDS)); }
                    catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
                });
        var revoked = devices.issue();
        var other = devices.issue();
        try (var workers = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var revoke = workers.submit(() -> devices.revoke(revoked.id()));
            try {
                assertTrue(cleanupEntered.await(1, java.util.concurrent.TimeUnit.SECONDS));
                var authentication = workers.submit(() -> devices.authenticate("Bearer " + other.token()));
                assertEquals(other.id(), authentication.get(1, java.util.concurrent.TimeUnit.SECONDS));
                assertNull(devices.authenticate("Bearer " + revoked.token()));
            } finally { finishCleanup.countDown(); }
            assertTrue(revoke.get(1, java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test void revocationFencesConcurrentStreamRegistration() throws Exception {
        try (var streams = new dev.devdeck.system.TelemetryEvents()) {
            var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(),
                    temp.resolve("raced-devices.json").toString(), "",
                    event -> streams.revoke((DeviceCredentialStore.DeviceRevoked) event));
            var issued = devices.issue();
            devices.whileAuthorized(issued.id(), () -> streams.connect(null, false, issued.id()));
            assertEquals(1, streams.connectedClients());
            assertTrue(devices.revoke(issued.id()));
            assertEquals(0, streams.connectedClients());
            assertThrows(ResponseStatusException.class, () -> devices.whileAuthorized(issued.id(),
                    () -> streams.connect(null, false, issued.id())));
            assertEquals(0, streams.connectedClients());
        }
    }

    @Test void racingRevokeAndRegistrationNeverLeavesARevokedSubscriber() throws Exception {
        try (var streams = new dev.devdeck.system.TelemetryEvents();
             var workers = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(),
                    temp.resolve("concurrent-devices.json").toString(), "",
                    event -> streams.revoke((DeviceCredentialStore.DeviceRevoked) event));
            for (int i = 0; i < 20; i++) {
                var issued = devices.issue();
                var start = new java.util.concurrent.CountDownLatch(1);
                var connect = workers.submit(() -> {
                    start.await();
                    try { devices.whileAuthorized(issued.id(), () -> streams.connect(null, false, issued.id())); }
                    catch (ResponseStatusException ex) { assertEquals(401, ex.getStatusCode().value()); }
                    return null;
                });
                var revoke = workers.submit(() -> { start.await(); assertTrue(devices.revoke(issued.id())); return null; });
                start.countDown();
                connect.get(3, java.util.concurrent.TimeUnit.SECONDS);
                revoke.get(3, java.util.concurrent.TimeUnit.SECONDS);
                assertEquals(0, streams.connectedClients());
            }
        }
    }

    @Test void ownerApprovalIsMandatoryAndRefreshRotatesAcrossRestarts() throws Exception {
        var path = temp.resolve("devices.json");
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), path.toString(), "", event -> {});
        var identity = new ServerIdentityStore(temp.resolve("host").toString());
        var pairing = new PairingService(devices, "ignored-environment-secret", identity, temp.resolve("state").toString(), "");
        assertFalse(pairing.available());
        var invite = pairing.invite();
        var request = pairing.begin(invite.sessionId(), invite.code(), "Phone", PermissionProfile.BASIC_CONTROL, "loopback");
        assertTrue(devices.list().isEmpty());
        assertTrue(pairing.claim(request.requestId(), request.ticket(), "loopback") instanceof java.util.Map);
        assertThrows(ResponseStatusException.class, () -> pairing.begin(invite.sessionId(), invite.code(), "Other", PermissionProfile.FULL_CONTROL, "loopback"));
        pairing.decide(request.requestId(), true, PermissionProfile.MONITOR_ONLY);
        var grant = (PairingService.Paired) pairing.claim(request.requestId(), request.ticket(), "loopback");
        assertEquals(PermissionProfile.MONITOR_ONLY, grant.profile());
        assertEquals(grant.deviceId(), devices.authenticate("Bearer " + grant.token()));
        assertFalse(Files.readString(path).contains(grant.token()));
        assertFalse(Files.readString(path).contains(grant.refreshToken()));
        assertThrows(ResponseStatusException.class, () -> pairing.claim(request.requestId(), request.ticket(), "loopback"));
        var restarted = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), path.toString(), "", event -> {});
        assertNull(restarted.authenticate("Bearer " + grant.token()));
        var rotated = restarted.refresh(grant.deviceId(), grant.refreshToken());
        assertThrows(ResponseStatusException.class, () -> restarted.refresh(grant.deviceId(), grant.refreshToken()));
        restarted.setProfile(grant.deviceId(), PermissionProfile.BASIC_CONTROL);
        assertNull(restarted.authenticate("Bearer " + rotated.token()));
        var changed = restarted.refresh(grant.deviceId(), rotated.refreshToken());
        assertEquals(PermissionProfile.BASIC_CONTROL, changed.profile());
        assertTrue(restarted.revoke(grant.deviceId()));
        assertNull(restarted.authenticate("Bearer " + changed.token()));
        assertThrows(ResponseStatusException.class, () -> restarted.refresh(grant.deviceId(), changed.refreshToken()));
    }
    @Test void expiredAccessPairingAndRefreshAreDenied() {
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), temp.resolve("expiry.json").toString(), "", event -> {});
        var issued = devices.issue();
        devices.clock(java.time.Clock.offset(java.time.Clock.systemUTC(), java.time.Duration.ofMinutes(6)));
        assertNull(devices.authenticate("Bearer " + issued.token()));
        devices.clock(java.time.Clock.offset(java.time.Clock.systemUTC(), java.time.Duration.ofDays(31)));
        assertThrows(ResponseStatusException.class, () -> devices.refresh(issued.id(), issued.refreshToken()));
        var pairing = new PairingService(devices, "", new ServerIdentityStore(temp.resolve("expiry-host").toString()), "", "");
        var invitation = pairing.invite();
        pairing.clock(java.time.Clock.offset(java.time.Clock.systemUTC(), java.time.Duration.ofMinutes(3)));
        assertThrows(ResponseStatusException.class, () -> pairing.begin(invitation.sessionId(), invitation.code(), "Phone", PermissionProfile.FULL_CONTROL, "loopback"));
    }
    @Test void onlyOneConcurrentNegotiationConsumesInvitation() throws Exception {
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), temp.resolve("parallel.json").toString(), "", event -> {});
        var pairing = new PairingService(devices, "", new ServerIdentityStore(temp.resolve("parallel-host").toString()), "", "");
        var invitation = pairing.invite(); var successes = new AtomicInteger();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i=0;i<8;i++) tasks.add(pool.submit(() -> {
                try { pairing.begin(invitation.sessionId(), invitation.code(), "Phone", PermissionProfile.FULL_CONTROL, "loopback"); successes.incrementAndGet(); }
                catch (ResponseStatusException expected) { assertEquals(410, expected.getStatusCode().value()); }
            }));
            for (var task : tasks) task.get();
        }
        assertEquals(1, successes.get()); assertTrue(devices.list().isEmpty());
    }
    @Test void permissionProfilesNeverGrantOwnerAccess() {
        for (var profile : PermissionProfile.values()) assertFalse(profile.permits("POST", "/api/v1/local/pairing/open"));
        assertFalse(PermissionProfile.MONITOR_ONLY.permits("PUT", "/api/v1/audio/volume"));
        assertTrue(PermissionProfile.BASIC_CONTROL.permits("PUT", "/api/v1/audio/volume"));
        assertFalse(PermissionProfile.BASIC_CONTROL.permits("POST", "/api/v1/apps/editor/launch"));
        assertTrue(PermissionProfile.FULL_CONTROL.permits("POST", "/api/v1/apps/editor/launch"));
    }

    @Test void serverIdentitySurvivesStoreRecreation() {
        var path = temp.resolve("server-id").toString();
        var first = new ServerIdentityStore(path).id();
        assertEquals(first, new ServerIdentityStore(path).id());
    }

    @Test void independentInstallationsNeverShareIdentityAndCorruptionFailsClosed() throws Exception {
        var first = new ServerIdentityStore(temp.resolve("first-host").toString()).id();
        assertNotEquals(first, new ServerIdentityStore(temp.resolve("second-host").toString()).id());
        Files.writeString(temp.resolve("first-host"), "corrupted");
        assertThrows(IllegalStateException.class, () -> new ServerIdentityStore(temp.resolve("first-host").toString()));
    }
    @Test void pairingAttemptsAreBoundedAndRejectedRequestsNeverIssueCredentials() {
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), temp.resolve("limited.json").toString(), "", event -> {});
        var pairing = new PairingService(devices, "", new ServerIdentityStore(temp.resolve("limited-host").toString()), "", "");
        for (int i=0;i<80;i++) assertThrows(ResponseStatusException.class, () -> pairing.begin("unknown", "A".repeat(43), "Phone", PermissionProfile.FULL_CONTROL, "same-address"));
        assertEquals(429, assertThrows(ResponseStatusException.class, () -> pairing.begin("unknown", "A".repeat(43), "Phone", PermissionProfile.FULL_CONTROL, "same-address")).getStatusCode().value());
        var invite = pairing.invite(); var request = pairing.begin(invite.sessionId(), invite.code(), "Phone", PermissionProfile.FULL_CONTROL, "other-address");
        pairing.decide(request.requestId(), false, PermissionProfile.MONITOR_ONLY);
        assertEquals(410, assertThrows(ResponseStatusException.class, () -> pairing.claim(request.requestId(), request.ticket(), "other-address")).getStatusCode().value());
        assertTrue(devices.list().isEmpty());
    }
    @Test void commandIdsAreScopedBoundedAndPayloadSafe() {
        var store = new IdempotencyStore();
        var id = UUID.randomUUID();
        var count = new AtomicInteger();
        assertEquals("sent", store.execute("phone-a", "app.launch", id, "editor", () -> {
            count.incrementAndGet(); return "sent";
        }));
        assertEquals("sent", store.execute("phone-a", "app.launch", id, "editor", () -> {
            count.incrementAndGet(); return "duplicate";
        }));
        assertEquals(1, count.get());
        assertThrows(ResponseStatusException.class, () -> store.execute("phone-a", "app.launch", id, "terminal", () -> "bad"));
        assertEquals("unknown", store.status("phone-b", "app.launch", id).state());
        assertEquals("unknown", store.status("phone-a", "media.command", id).state());
        assertEquals("unknown", new IdempotencyStore().status("phone-a", "app.launch", id).state());
        assertEquals("completed", store.status("phone-a", "app.launch", id).state());
    }

    @Test void ambiguousCommandResultsAreNotRetried() {
        var store = new IdempotencyStore();
        var id = UUID.randomUUID();
        var count = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> store.execute("phone-a", "media.next", id, "next", () -> {
            count.incrementAndGet(); throw new IllegalStateException("response lost");
        }));
        assertEquals("unknown", store.status("phone-a", "media.command", id).state());
        assertThrows(ResponseStatusException.class, () -> store.execute("phone-a", "media.next", id, "next", () -> {
            count.incrementAndGet(); return "duplicate";
        }));
        assertEquals(1, count.get());
    }
}
