package dev.devdeck.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.context.ApplicationEventPublisher;

@Component
public class DeviceCredentialStore {
    public record DeviceRevoked(String deviceId) {}
    record Device(String id, String tokenHash, Instant createdAt) {}
    record Summary(String id, Instant createdAt) {}
    record Issued(String id, String token) {}

    private final ObjectMapper mapper;
    private final Path file;
    private final String legacyToken;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Device> devices = new LinkedHashMap<>();

    DeviceCredentialStore(ObjectMapper mapper,
                          @Value("${devdeck.devices-file:${user.home}/.devdeck/paired-devices.json}") String file,
                          @Value("${devdeck.device-token:}") String legacyToken, ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.file = Path.of(file);
        this.legacyToken = legacyToken;
        this.events = events;
        load();
    }

    public synchronized String authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return null;
        var token = authorization.substring(7);
        if (token.isBlank()) return null;
        if (!legacyToken.isBlank() && MessageDigest.isEqual(
                legacyToken.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                token.getBytes(java.nio.charset.StandardCharsets.UTF_8))) return "legacy";
        var hash = hash(token);
        return devices.containsKey(hash) ? devices.get(hash).id() : null;
    }

    synchronized Issued issue() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        var token = HexFormat.of().formatHex(bytes);
        var hash = hash(token);
        var id = UUID.randomUUID().toString();
        devices.put(hash, new Device(id, hash, Instant.now()));
        save();
        return new Issued(id, token);
    }

    synchronized List<Summary> list() {
        return devices.values().stream().map(d -> new Summary(d.id(), d.createdAt())).toList();
    }

    boolean revoke(String id) {
        synchronized (this) {
            var previous = new LinkedHashMap<>(devices);
            if (!devices.entrySet().removeIf(entry -> entry.getValue().id().equals(id))) return false;
            try { save(); }
            catch (RuntimeException ex) { devices.clear(); devices.putAll(previous); throw ex; }
        }
        // Listener cleanup must never hold the global credential lock while a client is slow.
        events.publishEvent(new DeviceRevoked(id));
        return true;
    }

    // Registration and revocation share this lock, closing the authenticate-to-subscribe race.
    public synchronized <T> T whileAuthorized(String deviceId, java.util.function.Supplier<T> action) {
        if (!("legacy".equals(deviceId) && !legacyToken.isBlank())
                && devices.values().stream().noneMatch(device -> device.id().equals(deviceId)))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
        return action.get();
    }

    private void load() {
        if (!Files.isRegularFile(file)) return;
        try {
            var loaded = mapper.readValue(file.toFile(), Device[].class);
            for (var device : loaded) {
                if (device.id() != null && device.tokenHash() != null && device.createdAt() != null)
                    devices.put(device.tokenHash(), device);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Paired device credentials could not be read", e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            var tmp = Files.createTempFile(file.toAbsolutePath().getParent(), ".paired-devices-", ".tmp");
            try {
                mapper.writeValue(tmp.toFile(), devices.values());
                try { Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(tmp); }
        } catch (IOException e) {
            throw new IllegalStateException("Paired device credentials could not be saved", e);
        }
    }

    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
