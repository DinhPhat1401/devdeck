package dev.devdeck.connection;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class PairingService {
    record Invitation(int version, String sessionId, String code, Instant expiresAt, String serverId) {}
    record Negotiation(String requestId, String ticket, String verification, Instant expiresAt, String state) {}
    record Pending(String requestId, String deviceName, PermissionProfile requestedProfile, String verification, Instant requestedAt, Instant expiresAt, String state) {}
    record Paired(String deviceId, String token, Instant expiresAt, String refreshToken, Instant refreshExpiresAt,
                  PermissionProfile profile, String serverId, String serverName) {}
    private static final SecureRandom RANDOM = new SecureRandom();
    private final DeviceCredentialStore credentials;
    private final ServerIdentityStore identity;
    private final Map<String, Attempt> attempts = new HashMap<>();
    private Session session;
    private Request pending;
    private Clock clock = Clock.systemUTC();
    private record Session(String id, String hash, Instant expires) {}
    private record Attempt(int count, Instant reset) {}
    private static final class Request {
        String id, ticketHash, name, verification, state = "PENDING";
        PermissionProfile requested, approved;
        Instant created, expires;
    }
    // Old environment invitations are deliberately ignored. Every session needs a fresh owner action.
    PairingService(DeviceCredentialStore credentials, @Value("${devdeck.pairing-code:}") String unusedCode,
                   ServerIdentityStore identity, @Value("${devdeck.pairing-state-file:${user.home}/.devdeck/pairing-state}") String unusedFile,
                   @Value("${devdeck.pairing-expires-at:}") String unusedExpiry) {
        this.credentials = credentials; this.identity = identity;
    }
    void clock(Clock value) { clock = value; }
    synchronized Invitation invite() {
        String code = secret(); Instant expiry = clock.instant().plusSeconds(120);
        session = new Session(UUID.randomUUID().toString(), hash(code), expiry);
        pending = null;
        return new Invitation(2, session.id(), code, expiry, identity.id());
    }
    synchronized boolean available() { return session != null && clock.instant().isBefore(session.expires()); }
    synchronized void cancel() { session = null; pending = null; }
    synchronized Negotiation begin(String sessionId, String code, String name, PermissionProfile profile, String remote) {
        budget(remote);
        if (!available() || !session.id().equals(sessionId) || !equal(session.hash(), hash(code)))
            throw new ResponseStatusException(HttpStatus.GONE, "Pairing unavailable, expired or consumed");
        var request = new Request(); request.id = UUID.randomUUID().toString();
        String ticket = secret(); request.ticketHash = hash(ticket); request.name = name; request.requested = profile;
        request.created = clock.instant(); request.expires = session.expires();
        // Both devices compare this value; it is not an authentication PIN.
        request.verification = hash(session.id() + ":" + code + ":" + request.id).substring(0, 12).toUpperCase(Locale.ROOT);
        pending = request; session = null;
        return new Negotiation(request.id, ticket, request.verification, request.expires, request.state);
    }
    synchronized Pending pending() {
        if (pending == null || !clock.instant().isBefore(pending.expires)) return null;
        return new Pending(pending.id, pending.name, pending.requested, pending.verification, pending.created, pending.expires, pending.state);
    }
    synchronized void decide(String id, boolean approve, PermissionProfile profile) {
        if (pending() == null || !pending.id.equals(id) || !"PENDING".equals(pending.state))
            throw new ResponseStatusException(HttpStatus.GONE, "Pairing request no longer pending");
        pending.approved = Objects.requireNonNull(profile);
        pending.state = approve ? "APPROVED" : "REJECTED";
    }
    synchronized Object claim(String id, String ticket, String remote) {
        budget(remote);
        if (pending() == null || !pending.id.equals(id) || !equal(pending.ticketHash, hash(ticket)))
            throw new ResponseStatusException(HttpStatus.GONE, "Pairing request unavailable");
        if ("PENDING".equals(pending.state)) return Map.of("state", "PENDING", "verification", pending.verification);
        if (!"APPROVED".equals(pending.state)) throw new ResponseStatusException(HttpStatus.GONE, "Pairing request closed");
        var grant = credentials.issue(pending.name, pending.approved); pending.state = "CLAIMED";
        return new Paired(grant.id(), grant.token(), grant.expiresAt(), grant.refreshToken(), grant.refreshExpiresAt(),
                grant.profile(), identity.id(), localName());
    }
    static String localName() {
        try { return java.net.InetAddress.getLocalHost().getHostName(); } catch (Exception ex) { return "DEVDECK Host"; }
    }
    synchronized void rateLimit(String remote) { budget(remote); }
    private void budget(String remote) {
        var now = clock.instant(); attempts.entrySet().removeIf(e -> !now.isBefore(e.getValue().reset()));
        String key = remote == null ? "unknown" : remote;
        if (attempts.size() >= 2048 && !attempts.containsKey(key)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        var attempt = attempts.getOrDefault(key, new Attempt(0, now.plusSeconds(120)));
        if (attempt.count() >= 80) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        attempts.put(key, new Attempt(attempt.count() + 1, attempt.reset()));
    }
    private static String secret() { byte[] value = new byte[32]; RANDOM.nextBytes(value); return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    private static String hash(String value) {
        if (value == null || value.length() > 256) return "";
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private static boolean equal(String a, String b) { return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8)); }
}
