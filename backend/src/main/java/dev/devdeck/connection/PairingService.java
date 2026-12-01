package dev.devdeck.connection;

import java.net.InetAddress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class PairingService {
    record Paired(String deviceId, String token, String serverId, String serverName) {}
    private record Rate(int attempts, Instant windowStarted, Instant blockedUntil) {}
    private record PairingRecord(Instant expiresAt, boolean used) {}

    private static final Duration VALID_FOR = Duration.ofMinutes(10);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(10);
    private static final int MAX_RATE_ENTRIES = 2_048;
    private final DeviceCredentialStore credentials;
    private final ConcurrentHashMap<String, Rate> rates = new ConcurrentHashMap<>();
    record Invitation(String code, Instant expiresAt, String serverId) {}
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private byte[] configuredCodeDigest;
    private final ServerIdentityStore serverIdentity;
    private final Path stateFile;
    private final Map<String, PairingRecord> pairingHistory;
    private Instant expiresAt;
    private boolean used;

    PairingService(DeviceCredentialStore credentials,
                   @Value("${devdeck.pairing-code:}") String configuredCode,
                   ServerIdentityStore serverIdentity,
                   @Value("${devdeck.pairing-state-file:${user.home}/.devdeck/pairing-state}") String stateFile,
                   @Value("${devdeck.pairing-expires-at:}") String configuredExpiry) {
        this.credentials = credentials;

        this.configuredCodeDigest = configuredCode.isBlank() ? null : digest(configuredCode);
        this.serverIdentity = serverIdentity;
        this.stateFile = Path.of(stateFile).toAbsolutePath().normalize();
        this.pairingHistory = loadHistory(this.stateFile);
        String codeKey = configuredCodeDigest == null ? null : encode(configuredCodeDigest);
        PairingRecord existing = codeKey == null ? null : pairingHistory.get(codeKey);
        if (existing != null) {
            this.expiresAt = existing.expiresAt();
            this.used = existing.used();
        } else {
            this.expiresAt = parseExpiry(configuredExpiry);
            if (!configuredCode.isBlank()) {
                pairingHistory.put(codeKey, new PairingRecord(this.expiresAt, false));
                persistHistory(this.stateFile, pairingHistory);
            }
        }
    }

    synchronized Invitation invite() {
        var now = Instant.now();
        pairingHistory.entrySet().removeIf(entry -> entry.getValue().expiresAt().plus(Duration.ofDays(1)).isBefore(now));
        if (pairingHistory.size() >= 256)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Pairing issuance limit reached");
        byte[] entropy = new byte[24];
        RANDOM.nextBytes(entropy);
        String code = encode(entropy);
        var secret = digest(code);
        var deadline = now.plus(Duration.ofMinutes(5));
        pairingHistory.put(encode(secret), new PairingRecord(deadline, false));
        persistHistory(stateFile, pairingHistory);
        configuredCodeDigest = secret;
        expiresAt = deadline;
        used = false;
        return new Invitation(code, deadline, serverIdentity.id());
    }

    synchronized Paired exchange(String suppliedCode, String remoteAddress) {
        var key = safeAddress(remoteAddress);
        var now = Instant.now();
        var current = rateFor(key, now);
        if (now.isBefore(current.blockedUntil())) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        boolean matches = suppliedCode != null && configuredCodeDigest != null
                && MessageDigest.isEqual(configuredCodeDigest, digest(suppliedCode));
        if (!matches || now.isAfter(expiresAt) || used) {
            var attempts = current.attempts() + 1;
            rates.put(key, new Rate(attempts, current.windowStarted(), attempts >= 5 ? now.plus(RATE_WINDOW) : Instant.EPOCH));
            throw new ResponseStatusException(used || now.isAfter(expiresAt) ? HttpStatus.GONE : HttpStatus.UNAUTHORIZED,
                    "Pairing code invalid, expired or already used");
        }
        String codeKey = encode(configuredCodeDigest);
        pairingHistory.put(codeKey, new PairingRecord(expiresAt, true));
        persistHistory(stateFile, pairingHistory);
        used = true;
        rates.remove(key);
        var issued = credentials.issue();
        String serverName;
        try { serverName = java.net.InetAddress.getLocalHost().getHostName(); }
        catch (java.net.UnknownHostException e) { serverName = "DEVDECK computer"; }
        return new Paired(issued.id(), issued.token(), serverIdentity.id(), serverName);
    }

    private Rate rateFor(String key, Instant now) {
        var current = rates.get(key);
        if (current != null && now.isBefore(current.windowStarted().plus(RATE_WINDOW))) return current;
        if (current != null) rates.remove(key, current);
        if (rates.size() >= MAX_RATE_ENTRIES) {
            rates.entrySet().removeIf(entry -> now.isAfter(entry.getValue().windowStarted().plus(RATE_WINDOW))
                    && now.isAfter(entry.getValue().blockedUntil()));
            if (rates.size() >= MAX_RATE_ENTRIES)
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Pairing rate limit is full");
        }
        return new Rate(0, now, Instant.EPOCH);
    }

    private String safeAddress(String value) {
        try {
            var address = InetAddress.getByName(value);
            if (address.isLoopbackAddress()) return "loopback";
            return address.getHostAddress();
        } catch (Exception e) { return "unknown"; }
    }

    private Instant parseExpiry(String value) {
        if (value == null || value.isBlank()) return Instant.now().plus(VALID_FOR);
        try { return Instant.parse(value); }
        catch (Exception e) { throw new IllegalStateException("Invalid DEVDECK_PAIRING_EXPIRES_AT value", e); }
    }

    private static byte[] digest(String value) {
        try { return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable", e); }
    }

    private static String encode(byte[] digest) { return Base64.getUrlEncoder().withoutPadding().encodeToString(digest); }

    private static Map<String, PairingRecord> loadHistory(Path file) {
        var history = new TreeMap<String, PairingRecord>();
        try {
            if (!Files.exists(file)) return history;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\\t", -1);
                if (parts.length != 3 || parts[0].length() != 43) throw new IllegalStateException("Invalid pairing state record");
                Base64.getUrlDecoder().decode(parts[0]);
                boolean used;
                if ("true".equals(parts[2])) used = true;
                else if ("false".equals(parts[2])) used = false;
                else throw new IllegalStateException("Invalid pairing state flag");
                if (history.put(parts[0], new PairingRecord(Instant.parse(parts[1]), used)) != null)
                    throw new IllegalStateException("Duplicate pairing state record");
            }
            return history;
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Unable to read pairing state safely", e);
        }
    }

    private static void persistHistory(Path file, Map<String, PairingRecord> history) {
        Path parent = file.getParent();
        Path temporary = null;
        try {
            if (parent != null) Files.createDirectories(parent);
            temporary = Files.createTempFile(parent, "pairing-state-", ".tmp");
            var content = new StringBuilder();
            history.forEach((hash, record) -> content.append(hash).append('\t').append(record.expiresAt())
                    .append('\t').append(record.used()).append('\n'));
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to persist pairing state safely", e);
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }
}
