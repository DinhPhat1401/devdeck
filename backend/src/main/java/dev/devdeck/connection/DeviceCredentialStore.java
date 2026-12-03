package dev.devdeck.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Component
public class DeviceCredentialStore {
    public record DeviceRevoked(String deviceId) {}
    record Device(String id, String tokenHash, Instant createdAt, String name,
                  PermissionProfile profile, Instant refreshExpiresAt, boolean localOnly) {}
    record Summary(String id, Instant createdAt, String name, PermissionProfile profile, Instant refreshExpiresAt) {}
    record Issued(String id, String token, Instant expiresAt, String refreshToken, Instant refreshExpiresAt, PermissionProfile profile) {}
    private record Access(String id, Instant expiresAt) {}
    private final ObjectMapper mapper;
    private final Path file;
    private final String legacyToken;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Device> devices = new LinkedHashMap<>();
    private final Map<String, Access> access = new HashMap<>();
    private Clock clock = Clock.systemUTC();

    DeviceCredentialStore(ObjectMapper mapper,
                          @Value("${devdeck.devices-file:${user.home}/.devdeck/paired-devices.json}") String file,
                          @Value("${devdeck.device-token:}") String legacyToken, ApplicationEventPublisher events) {
        this.mapper = mapper; this.file = Path.of(file); this.legacyToken = legacyToken; this.events = events; load();
    }
    void clock(Clock value) { clock = value; }
    public synchronized String authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() > 256) return null;
        String token = authorization.substring(7);
        if (!legacyToken.isBlank() && equal(legacyToken, token)) return "legacy";
        Access grant = access.get(hash(token));
        if (grant == null || !clock.instant().isBefore(grant.expiresAt()) || !devices.containsKey(grant.id())) return null;
        return grant.id();
    }
    public synchronized PermissionProfile profile(String id) {
        if ("legacy".equals(id) && !legacyToken.isBlank()) return PermissionProfile.FULL_CONTROL;
        var device = devices.get(id);
        return device == null ? null : device.profile();
    }
    public synchronized Instant accessExpiry(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return Instant.EPOCH;
        if ("legacy".equals(authenticate(authorization))) return clock.instant().plusSeconds(120);
        var grant = access.get(hash(authorization.substring(7)));
        return grant == null ? Instant.EPOCH : grant.expiresAt();
    }
    // Package-private convenience for isolated fixtures; production issuance is only through approved pairing claims.
    synchronized Issued issue() { return issue("Test controller", PermissionProfile.FULL_CONTROL); }
    synchronized Issued issue(String name, PermissionProfile profile) {
        if (devices.size() >= 64) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Device registry limit reached");
        String id = UUID.randomUUID().toString(), refresh = secret();
        var device = new Device(id, hash(refresh), clock.instant(), name, Objects.requireNonNull(profile), clock.instant().plus(Duration.ofDays(30)), false);
        devices.put(id, device);
        try { save(); } catch (RuntimeException ex) { devices.remove(id); throw ex; }
        return grant(device, refresh);
    }
    public synchronized boolean localOnly(String id) { return "legacy".equals(id) || devices.containsKey(id) && devices.get(id).localOnly(); }
    synchronized Issued issueBrowser() {
        var now = clock.instant();
        devices.entrySet().removeIf(e -> e.getValue().localOnly() && now.isAfter(e.getValue().createdAt().plusSeconds(300)));
        if (devices.size() >= 64) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        var device = new Device(UUID.randomUUID().toString(), "", now, "Local browser", PermissionProfile.FULL_CONTROL, now, true);
        devices.put(device.id(), device); return grant(device, "");
    }
    synchronized Issued refresh(String id, String supplied) {
        var device = devices.get(id);
        if (device == null || device.localOnly() || supplied == null || supplied.length() > 128 || !equal(device.tokenHash(), hash(supplied))
                || !clock.instant().isBefore(device.refreshExpiresAt())) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh credential invalid or expired");
        String replacement = secret();
        var changed = new Device(id, hash(replacement), device.createdAt(), device.name(), device.profile(), clock.instant().plus(Duration.ofDays(30)), false);
        devices.put(id, changed);
        try { save(); } catch (RuntimeException ex) { devices.put(id, device); throw ex; }
        return grant(changed, replacement);
    }
    private Issued grant(Device device, String refresh) {
        access.entrySet().removeIf(e -> !clock.instant().isBefore(e.getValue().expiresAt()));
        // A lost refresh acknowledgement cannot leave an unbounded number of access tokens.
        access.entrySet().removeIf(e -> e.getValue().id().equals(device.id()));
        String token = secret(); Instant expires = clock.instant().plusSeconds(300);
        access.put(hash(token), new Access(device.id(), expires));
        return new Issued(device.id(), token, expires, refresh, device.refreshExpiresAt(), device.profile());
    }
    synchronized List<Summary> list() {
        return devices.values().stream().map(d -> new Summary(d.id(), d.createdAt(), d.name(), d.profile(), d.refreshExpiresAt())).toList();
    }
    void setProfile(String id, PermissionProfile profile) {
        synchronized (this) {
            var previous = devices.get(id);
            if (previous == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            devices.put(id, new Device(id, previous.tokenHash(), previous.createdAt(), previous.name(), profile, previous.refreshExpiresAt(), previous.localOnly()));
            try { save(); } catch (RuntimeException ex) { devices.put(id, previous); throw ex; }
            access.entrySet().removeIf(e -> e.getValue().id().equals(id));
        }
        events.publishEvent(new DeviceRevoked(id));
    }
    boolean revoke(String id) {
        synchronized (this) {
            var previous = devices.remove(id);
            if (previous == null) return false;
            try { save(); } catch (RuntimeException ex) { devices.put(id, previous); throw ex; }
            access.entrySet().removeIf(e -> e.getValue().id().equals(id));
        }
        events.publishEvent(new DeviceRevoked(id)); return true;
    }
    public synchronized <T> T whileAuthorized(String deviceId, java.util.function.Supplier<T> action) {
        if (!("legacy".equals(deviceId) && !legacyToken.isBlank()) && !devices.containsKey(deviceId))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return action.get();
    }
    private void load() {
        if (!Files.isRegularFile(file)) return;
        try {
            var loaded = mapper.readValue(file.toFile(), Device[].class);
            if (loaded.length > 64) throw new IllegalStateException("Device registry limit exceeded");
            for (var device : loaded) {
                // Legacy permanent tokens have no approved profile/expiry. Preserve the file, require secure re-pairing.
                if (device.localOnly() || device.profile() == null || device.refreshExpiresAt() == null) continue;
                if (device.id() == null || device.tokenHash() == null || device.createdAt() == null
                        || !device.tokenHash().matches("[0-9a-f]{64}") || devices.put(device.id(), device) != null)
                    throw new IllegalStateException("Invalid device registry");
            }
        } catch (IOException e) { throw new IllegalStateException("Paired device credentials could not be read", e); }
    }
    private void save() {
        Path temporary = null;
        try {
            var parent = file.toAbsolutePath().getParent(); Files.createDirectories(parent);
            temporary = Files.createTempFile(parent, ".paired-devices-", ".tmp");
            mapper.writeValue(temporary.toFile(), devices.values().stream().filter(d -> !d.localOnly()).toList());
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new IllegalStateException("Paired device credentials could not be saved atomically", e); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) {} }
    }
    private String secret() { byte[] bytes = new byte[32]; random.nextBytes(bytes); return HexFormat.of().formatHex(bytes); }
    private static boolean equal(String a, String b) { return MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.UTF_8), b.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    private static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
