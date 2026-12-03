package dev.devdeck.system;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import dev.devdeck.connection.DeviceCredentialStore.DeviceRevoked;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@Slf4j
public class TelemetryEvents implements AutoCloseable {
    public static final String AUTHENTICATED_STREAM_ATTRIBUTE = TelemetryEvents.class.getName() + ".authenticated";
    private static final int MAX_CLIENTS = 64;
    private static final Duration MAX_CLIENT_LAG = Duration.ofSeconds(30);
    private static final Duration MAX_SNAPSHOT_AGE = Duration.ofSeconds(10);
    private final Map<SseEmitter, Client> clients = new ConcurrentHashMap<>();
    private final AtomicInteger clientCount = new AtomicInteger();
    private final AtomicLong sequence = new AtomicLong();
    private final AtomicLong lastPublishedAt = new AtomicLong();
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(4, 4, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128), runnable -> {
                var thread = new Thread(runnable, "devdeck-sse-sender");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    public SseEmitter connect(Telemetry.Snapshot current) {
        return connect(current, false, "test");
    }

    public SseEmitter connect(Telemetry.Snapshot current, boolean eco, String deviceId) {
        return connect(current, eco, deviceId, Instant.now().plusSeconds(120));
    }
    public SseEmitter connect(Telemetry.Snapshot current, boolean eco, String deviceId, Instant expiresAt) {
        if (!Instant.now().isBefore(expiresAt)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (clientCount.incrementAndGet() > MAX_CLIENTS) {
            clientCount.decrementAndGet();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telemetry client limit reached");
        }
        var emitter = new SseEmitter(Math.max(1L, Math.min(120_000L, expiresAt.toEpochMilli() - System.currentTimeMillis())));
        var client = new Client(emitter, eco, deviceId, expiresAt);
        clients.put(emitter, client);
        emitter.onCompletion(() -> disconnect(emitter));
        emitter.onTimeout(() -> disconnect(emitter));
        emitter.onError(error -> disconnect(emitter));
        if (current != null) send(client, current, sequence.get());
        return emitter;
    }

    void publish(Telemetry.Snapshot snapshot) {
        long id = sequence.incrementAndGet();
        lastPublishedAt.set(System.currentTimeMillis());
        for (var client : clients.values()) {
            if (!client.eco || System.currentTimeMillis() - client.lastDeliveredAt.get() >= 2500)
                dispatch(client, snapshot, id);
        }
    }

    private void dispatch(Client client, Telemetry.Snapshot snapshot, long id) {
        if (!client.pending.compareAndSet(false, true)) return;
        try { sender.execute(() -> {
            try { send(client, snapshot, id); } finally { client.pending.set(false); }
        }); }
        catch (RuntimeException ex) {
            client.pending.set(false);
            log.debug("Dropping telemetry event because the bounded sender is full");
        }
    }

    private void send(Client client, Telemetry.Snapshot snapshot, long id) {
        synchronized (client) {
            if (client.closed.get()) return;
            if (!Instant.now().isBefore(client.expiresAt)) { remove(client); client.emitter.complete(); return; }
            try {
                client.emitter.send(SseEmitter.event().id(Long.toString(id)).name("telemetry")
                        .reconnectTime(3000).data(snapshot.metrics(), MediaType.APPLICATION_JSON));
                client.lastDeliveredAt.set(System.currentTimeMillis());
            } catch (IOException | IllegalStateException ex) {
                remove(client);
                try { client.emitter.completeWithError(ex); }
                catch (IllegalStateException ignored) { }
            }
        }
    }

    @Scheduled(fixedDelay = 5000)
    void cleanup() {
        long now = System.currentTimeMillis();
        long last = lastPublishedAt.get();
        boolean stale = last == 0 || now - last > MAX_SNAPSHOT_AGE.toMillis();
        for (var client : clients.values()) {
            if (now >= client.expiresAt.toEpochMilli()) { remove(client); client.emitter.complete(); }
            else if (stale && now - client.lastDeliveredAt.get() >= 4000) {
                dispatchStale(client);
            } else if (now - client.lastDeliveredAt.get() > MAX_CLIENT_LAG.toMillis()) {
                remove(client);
                client.emitter.complete();
            }
        }
    }

    private void dispatchStale(Client client) {
        if (client.closed.get()) return;
            if (!Instant.now().isBefore(client.expiresAt)) { remove(client); client.emitter.complete(); return; }
        try {
            sender.execute(() -> {
                synchronized (client) {
                    if (client.closed.get()) return;
            if (!Instant.now().isBefore(client.expiresAt)) { remove(client); client.emitter.complete(); return; }
                    try {
                        client.emitter.send(SseEmitter.event().name("stale").reconnectTime(3000)
                                .data(Map.of("status", "unavailable", "reason", "Telemetry snapshot is stale.")));
                        client.lastDeliveredAt.set(System.currentTimeMillis());
                    } catch (IOException | IllegalStateException ex) {
                        log.debug("Telemetry client disconnected while receiving stale notification");
                        remove(client);
                    }
                }
            });
        } catch (RuntimeException ex) {
            client.emitter.complete();
        }
    }

    private void remove(Client client) {
        if (client.closed.compareAndSet(false, true)) {
            clients.remove(client.emitter);
            clientCount.decrementAndGet();
        }
    }

    void disconnect(SseEmitter emitter) {
        var client = clients.get(emitter);
        if (client != null) remove(client);
    }

    @EventListener
    public void revoke(DeviceRevoked event) {
        for (var client : clients.values()) {
            if (client.deviceId.equals(event.deviceId())) {
                // Fence queued work immediately; a frame already in flight cannot be recalled.
                remove(client);
                client.emitter.complete();
            }
        }
    }

    public int ecoClients() { return (int) clients.values().stream().filter(c -> c.eco).count(); }

    public int connectedClients() { return clientCount.get(); }
    long currentSequence() { return sequence.get(); }

    @Override public void close() {
        for (var client : clients.values()) {
            remove(client);
            client.emitter.complete();
        }
        sender.shutdownNow();
    }

    private static final class Client {
        private final SseEmitter emitter;
        private final AtomicBoolean pending = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicLong lastDeliveredAt = new AtomicLong(System.currentTimeMillis());
        private final boolean eco;
        private final String deviceId;
        private final Instant expiresAt;
        private Client(SseEmitter emitter, boolean eco, String deviceId, Instant expiresAt) {
            this.expiresAt = expiresAt;
            this.emitter = emitter; this.eco = eco; this.deviceId = deviceId;
        }
    }
}
