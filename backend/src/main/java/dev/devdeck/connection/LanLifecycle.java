package dev.devdeck.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.devdeck.control.WindowsAgentClient;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.jmdns.*;
import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.boot.web.embedded.tomcat.TomcatWebServer;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** One background LAN listener and DNS-SD owner; ordinary telemetry and REST never perform discovery. */
@Component
class LanLifecycle implements AutoCloseable {
    record Policy(boolean enabled, String interfaceId) {}
    record Status(boolean enabled, String address, int port, String hostname, String reason) {}
    private final ObjectMapper mapper;
    private final WindowsAgentClient agent;
    private final ServerIdentityStore identity;
    private final Path file, keystore;
    private final String password;
    private final int port;
    private final PairingService pairing;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> { var t = new Thread(r, "devdeck-lan-lifecycle"); t.setDaemon(true); return t; });
    private volatile Status status;
    private volatile boolean closed;
    private org.apache.catalina.Service service;
    private Connector connector;
    private JmDNS discovery;
    private ServiceInfo advertisement;
    LanLifecycle(ObjectMapper mapper, WindowsAgentClient agent, ServerIdentityStore identity, PairingService pairing,
                 @Value("${devdeck.lan-policy-file:${user.home}/.devdeck/lan-policy.json}") String file,
                 @Value("${devdeck.network.keystore:}") String keystore, @Value("${devdeck.network.keystore-password:}") String password,
                 @Value("${devdeck.network.wifi-port:8443}") int port) {
        this.mapper = mapper; this.agent = agent; this.identity = identity; this.pairing = pairing;
        this.file = Path.of(file); this.keystore = Path.of(keystore); this.password = password; this.port = port;
        this.status = new Status(false, "", port, hostname(), "LAN disabled until the owner selects a private network interface");
    }
    String hostname() { return "devdeck-" + identity.id().replace("-", "") + ".local"; }
    Status status() { return status; }
    List<WindowsAgentClient.LanInterface> interfaces() { return Objects.requireNonNullElse(agent.lanInterfaces(), List.of()); }
    synchronized Policy policy() {
        if (!Files.exists(file)) return new Policy(false, "");
        try {
            if (Files.size(file) > 4096) throw new IllegalStateException("LAN policy oversized");
            return mapper.readValue(file.toFile(), Policy.class);
        } catch (java.io.IOException ex) { throw new IllegalStateException("Invalid LAN policy", ex); }
    }
    synchronized void configure(Policy policy) {
        if (policy.interfaceId() == null || policy.interfaceId().length() > 64) throw new IllegalArgumentException("Invalid interface selection");
        if (policy.enabled() && interfaces().stream().noneMatch(n -> n.id().equalsIgnoreCase(policy.interfaceId()) && "PRIVATE".equals(n.category()) && !n.addresses().isEmpty()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Select an available Windows private network interface");
        Path temp = null;
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            temp = Files.createTempFile(file.toAbsolutePath().getParent(), ".lan-policy-", ".tmp"); mapper.writeValue(temp.toFile(), policy);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException ex) { throw new IllegalStateException("Could not persist LAN approval", ex); }
        finally { if (temp != null) try { Files.deleteIfExists(temp); } catch (java.io.IOException ignored) {} }
        worker.execute(this::reconcileSafely);
    }
    @EventListener void ready(WebServerInitializedEvent event) {
        if (event.getWebServer() instanceof TomcatWebServer tomcat) {
            service = tomcat.getTomcat().getService(); worker.scheduleWithFixedDelay(this::reconcileSafely, 1, 3, TimeUnit.SECONDS);
        }
    }
    private synchronized void reconcileSafely() {
        if (closed || service == null) return;
        try { reconcile(); }
        catch (Exception ex) { disable("LAN unavailable; check private interface, Agent, TLS setup and port ownership"); }
    }
    private void reconcile() throws Exception {
        var policy = policy();
        if (!policy.enabled()) { disable("LAN disabled by owner"); return; }
        var approved = interfaces().stream().filter(n -> n.id().equalsIgnoreCase(policy.interfaceId()) && "PRIVATE".equals(n.category())).findFirst();
        String address = approved.stream().flatMap(n -> n.addresses().stream()).filter(LanLifecycle::assignedPrivate).findFirst().orElse("");
        if (address.isBlank()) { disable("Approved adapter unavailable or no longer private"); return; }
        if (!status.enabled() || !status.address().equals(address)) {
            disable("Rebinding approved private adapter");
            connector = NetworkTlsConfiguration.tlsConnector(address, port, keystore, password, "PKCS12");
            service.addConnector(connector);
            if (!connector.getState().isAvailable()) throw new IllegalStateException("LAN listener failed");
            status = new Status(true, address, port, hostname(), "TLS active; controller authentication still required");
            try {
                discovery = JmDNS.create(InetAddress.getByName(address), hostname());
                advertisement = ServiceInfo.create("_devdeck._tcp.local.", "DEVDECK-" + identity.id().substring(0, 8), port, 0, 0, txt());
                discovery.registerService(advertisement);
            } catch (java.io.IOException ex) {
                if (discovery != null) discovery.close(); discovery = null;
                status = new Status(true, address, port, hostname(), "TLS active; multicast discovery unavailable, use manual address or trusted QR");
            }
        }
        if (advertisement != null) advertisement.setText(txt());
    }
    private Map<String,String> txt() { return Map.of("v", "2", "id", identity.id(), "host", hostname(), "name", PairingService.localName().substring(0, Math.min(32, PairingService.localName().length())), "pairing", Boolean.toString(pairing.available())); }
    static boolean assignedPrivate(String literal) {
        try {
            var address = InetAddress.getByName(literal); byte[] b = address.getAddress();
            boolean privateAddress = b.length == 4 ? Byte.toUnsignedInt(b[0]) == 10 || Byte.toUnsignedInt(b[0]) == 172 && Byte.toUnsignedInt(b[1]) >= 16 && Byte.toUnsignedInt(b[1]) <= 31 || Byte.toUnsignedInt(b[0]) == 192 && Byte.toUnsignedInt(b[1]) == 168 : (b[0] & 0xfe) == 0xfc;
            return privateAddress && NetworkInterface.getByInetAddress(address) != null;
        } catch (Exception ex) { return false; }
    }
    private void disable(String reason) {
        status = new Status(false, "", port, hostname(), reason);
        if (discovery != null) { try { discovery.close(); } catch (java.io.IOException ignored) {} discovery = null; advertisement = null; }
        if (connector != null && service != null) {
            service.removeConnector(connector);
            try { connector.stop(); connector.destroy(); } catch (org.apache.catalina.LifecycleException ignored) {} connector = null;
        }
    }
    @Override public synchronized void close() { closed = true; worker.shutdownNow(); disable("Host shutting down"); }
}
