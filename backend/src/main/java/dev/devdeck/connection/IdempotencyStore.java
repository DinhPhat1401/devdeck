package dev.devdeck.connection;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class IdempotencyStore {
    public record Status(String id, String operation, String state, Instant updatedAt) {}
    private static final int CAPACITY = 500;
    private static final Duration RETENTION = Duration.ofMinutes(30);
    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();

    public synchronized <T> T execute(String deviceId, String operation, UUID id, Object payload, Supplier<T> action) {
        cleanup();
        String key = deviceId + ":" + operation + ":" + id;
        String digest = digest(String.valueOf(payload));
        var existing = entries.get(key);
        if (existing != null) {
            if (!MessageDigest.isEqual(existing.payloadDigest.getBytes(StandardCharsets.US_ASCII), digest.getBytes(StandardCharsets.US_ASCII)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key reused with a different payload");
            if (!existing.state.equals("completed"))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Command outcome is pending or unknown; do not retry it");
            @SuppressWarnings("unchecked") T result = (T) existing.result;
            return result;
        }
        evictIfFull();
        var entry = new Entry(id.toString(), operation, digest, Instant.now());
        entries.put(key, entry);
        try {
            var result = action.get();
            entry.result = result;
            entry.state = "completed";
            entry.updatedAt = Instant.now();
            return result;
        } catch (RuntimeException failure) {
            entry.state = "unknown";
            entry.updatedAt = Instant.now();
            throw failure;
        }
    }

    public synchronized Status status(String deviceId, String operation, UUID id) {
        cleanup();
        return entries.entrySet().stream()
                .filter(entry -> entry.getKey().equals(deviceId + ":" + operation + ":" + id))
                .map(entry -> new Status(entry.getValue().id, entry.getValue().operation, entry.getValue().state, entry.getValue().updatedAt))
                .findFirst().orElse(new Status(id.toString(), operation, "unknown", null));
    }

    private void cleanup() {
        var cutoff = Instant.now().minus(RETENTION);
        entries.entrySet().removeIf(item -> !item.getValue().state.equals("pending") && item.getValue().updatedAt.isBefore(cutoff));
    }

    private void evictIfFull() {
        if (entries.size() < CAPACITY) return;
        var removable = entries.entrySet().stream().filter(entry -> !entry.getValue().state.equals("pending")).findFirst();
        if (removable.isEmpty()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Command status store is full");
        entries.remove(removable.get().getKey());
    }

    private String digest(String value) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static final class Entry {
        private final String id;
        private final String operation;
        private final String payloadDigest;
        private String state = "pending";
        private Instant updatedAt;
        private Object result;
        private Entry(String id, String operation, String payloadDigest, Instant updatedAt) {
            this.id = id; this.operation = operation; this.payloadDigest = payloadDigest; this.updatedAt = updatedAt;
        }
    }
}
