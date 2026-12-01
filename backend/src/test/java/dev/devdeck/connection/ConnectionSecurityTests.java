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

    @Test void pairingIssuesHashedCredentialsOnceAndSupportsRevocation() throws Exception {
        var path = temp.resolve("paired-devices.json");
        var devices = new DeviceCredentialStore(new ObjectMapper().findAndRegisterModules(), path.toString(), "");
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
                temp.resolve("invited-devices.json").toString(), "");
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
