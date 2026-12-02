package dev.devdeck.system;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.function.LongSupplier;

@Component
public class ResourceModeManager {
    public enum Mode { ACTIVE, ECO, STANDBY, PAUSED }
    public enum Preference { AUTO, ACTIVE, ECO, STANDBY, PAUSED }
    public record Status(Mode mode, Preference preference, int authenticatedClients, int subscriptions,
                         String authenticatedTransport, Instant lastContact) {}
    private record Contact(long expires, String route, Instant seen) {}

    private final LongSupplier ticker;
    private final long graceMs, leaseMs;
    private final Path file;
    private final Map<String, Contact> clients = new HashMap<>();
    private Preference preference = Preference.AUTO;
    private long lastDemand = Long.MIN_VALUE / 2;
    private boolean battery;
    private final boolean batteryEco;

    @Autowired
    public ResourceModeManager(@Value("${devdeck.monitor.grace-ms:20000}") long graceMs,
                               @Value("${devdeck.monitor.lease-ms:10000}") long leaseMs,
                               @Value("${devdeck.monitor.preference-file:}") String file,
                               @Value("${devdeck.monitor.battery-eco:true}") boolean batteryEco) {
        this(() -> System.nanoTime() / 1_000_000, graceMs, leaseMs, file.isBlank() ? null : Path.of(file), batteryEco);
    }

    ResourceModeManager(LongSupplier ticker, long graceMs, long leaseMs, Path file, boolean batteryEco) {
        if (graceMs < 0 || graceMs > 300_000 || leaseMs < 1 || leaseMs > 300_000)
            throw new IllegalArgumentException("Invalid monitoring demand timing");
        this.ticker = ticker;
        this.graceMs = graceMs;
        this.leaseMs = leaseMs;
        this.file = file;
        this.batteryEco = batteryEco;
        if (file != null && Files.exists(file)) {
            try { preference = Preference.valueOf(Files.readString(file).strip()); }
            catch (IOException ex) { throw new IllegalStateException("Could not load monitoring preference", ex); }
        }
    }

    public synchronized void heartbeat(String device, String verifiedRoute) {
        long now = ticker.getAsLong();
        var prior = clients.get(device);
        var route = verifiedRoute == null && prior != null ? prior.route() : verifiedRoute;
        clients.values().removeIf(value -> value.expires() <= now);
        if (clients.size() < 256 || clients.containsKey(device))
            clients.put(device, new Contact(now + leaseMs, route, Instant.now()));
        lastDemand = now;
    }

    public synchronized Status status(int high, int low) {
        long now = ticker.getAsLong();
        clients.values().removeIf(value -> value.expires() <= now);
        if (high + low > 0) lastDemand = now;
        Mode auto = high > 0 && !(battery && batteryEco) ? Mode.ACTIVE :
                high + low > 0 || !clients.isEmpty() || now - lastDemand < graceMs ? Mode.ECO : Mode.STANDBY;
        Mode mode = preference == Preference.AUTO ? auto : Mode.valueOf(preference.name());
        var last = clients.values().stream().filter(c -> "USB".equals(c.route()) || "WIFI".equals(c.route()))
                .max(Comparator.comparing(Contact::seen)).orElse(null);
        return new Status(mode, preference, clients.size(), high + low, last == null ? null : last.route(),
                last == null ? null : last.seen());
    }

    public synchronized void battery(boolean onBattery) { battery = onBattery; }

    public synchronized void setPreference(Preference value) {
        if (file != null) {
            Path temp = null;
            try {
                var target = file.toAbsolutePath();
                Files.createDirectories(target.getParent());
                temp = Files.createTempFile(target.getParent(), "mode-", ".tmp");
                Files.writeString(temp, value.name());
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                throw new IllegalStateException("Could not save monitoring preference", ex);
            } finally { if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {} }
        }
        preference = value;
    }
}
