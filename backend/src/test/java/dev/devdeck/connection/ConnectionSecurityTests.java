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

    @Test void pairingIssuesHashedCredentialsOnceAndSupportsRevocation() throws Exception {
        var path = temp.resolve("paired-devices.json");
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), path.toString(), "", event -> {});
        var identity = new ServerIdentityStore(temp.resolve("server-id").toString());
        var state = temp.resolve("pairing-state").toString();
        var code = "one-time-code-01234567890123456789";
        var expires = java.time.Instant.now().plusSeconds(300).toString();
        var pairing = new PairingService(devices, code, identity, state, expires);
        var paired = pairing.exchange(code, "127.0.0.1");

        assertEquals(identity.id(), paired.serverId());
        assertEquals(paired.deviceId(), devices.authenticate("Bearer " + paired.token()));
        assertFalse(Files.readString(path).contains(paired.token()));
        assertFalse(Files.readString(Path.of(state)).contains(code));
        assertTrue(devices.revoke(paired.deviceId()));
        assertNull(devices.authenticate("Bearer " + paired.token()));
        var repeated = assertThrows(ResponseStatusException.class,
                () -> pairing.exchange(code, "127.0.0.1"));
        assertEquals(410, repeated.getStatusCode().value());
        var restarted = new PairingService(devices, code, identity, state, java.time.Instant.now().plusSeconds(600).toString());
        var afterRestart = assertThrows(ResponseStatusException.class,
                () -> restarted.exchange(code, "127.0.0.1"));
        assertEquals(410, afterRestart.getStatusCode().value());
    }

    @Test void operatorInvitationsReplacePreviousCodeAndCannotBeReplayed() {
        var credentials = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(),
                temp.resolve("invited-devices.json").toString(), "", event -> {});
        var identity = new ServerIdentityStore(temp.resolve("invite-server-id").toString());
        var state = temp.resolve("invite-state").toString();
        var pairing = new PairingService(credentials, "", identity, state, "");
        var previous = pairing.invite();
        var current = pairing.invite();
        assertEquals(identity.id(), current.serverId());
        assertThrows(ResponseStatusException.class, () -> pairing.exchange(previous.code(), "127.0.0.1"));
        assertNotNull(pairing.exchange(current.code(), "127.0.0.1").token());
        assertEquals(410, assertThrows(ResponseStatusException.class,
                () -> pairing.exchange(current.code(), "127.0.0.1")).getStatusCode().value());
        var restarted = new PairingService(credentials, "", identity, state, "");
        assertThrows(ResponseStatusException.class, () -> restarted.exchange(current.code(), "127.0.0.1"));
    }

    @Test void serverIdentitySurvivesStoreRecreation() {
        var path = temp.resolve("server-id").toString();
        var first = new ServerIdentityStore(path).id();
        assertEquals(first, new ServerIdentityStore(path).id());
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
