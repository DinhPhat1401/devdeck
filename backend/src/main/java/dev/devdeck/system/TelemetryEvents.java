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
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@Slf4j
public class TelemetryEvents implements AutoCloseable {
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
            }, new ThreadPoolExecutor.DiscardOldestPolicy());

    public SseEmitter connect(Telemetry.Snapshot current) {
        if (clientCount.incrementAndGet() > MAX_CLIENTS) {
            clientCount.decrementAndGet();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telemetry client limit reached");
        }
        var emitter = new SseEmitter(0L);
        var client = new Client(emitter);
        clients.put(emitter, client);
        emitter.onCompletion(() -> disconnect(emitter));
        emitter.onTimeout(() -> disconnect(emitter));
        emitter.onError(error -> disconnect(emitter));
        send(client, current, sequence.get());
        return emitter;
    }

    void publish(Telemetry.Snapshot snapshot) {
        long id = sequence.incrementAndGet();
        lastPublishedAt.set(System.currentTimeMillis());
        for (var client : clients.values()) dispatch(client, snapshot, id);
    }

    private void dispatch(Client client, Telemetry.Snapshot snapshot, long id) {
        try { sender.execute(() -> send(client, snapshot, id)); }
        catch (RuntimeException ex) {
            log.debug("Dropping telemetry event because the bounded sender is full");
        }
    }

    private void send(Client client, Telemetry.Snapshot snapshot, long id) {
        if (client.closed.get()) return;
        try {
            client.emitter.send(SseEmitter.event().id(Long.toString(id)).name("telemetry")
                    .reconnectTime(3000).data(snapshot, MediaType.APPLICATION_JSON));
            client.lastDeliveredAt.set(System.currentTimeMillis());
        } catch (IOException | IllegalStateException ex) {
            remove(client);
            try { client.emitter.completeWithError(ex); }
            catch (IllegalStateException ignored) { }
        }
    }

    @Scheduled(fixedDelay = 5000)
    void cleanup() {
        long now = System.currentTimeMillis();
        long last = lastPublishedAt.get();
        boolean stale = last > 0 && now - last > MAX_SNAPSHOT_AGE.toMillis();
        for (var client : clients.values()) {
            if (stale) {
                dispatchStale(client);
            } else if (now - client.lastDeliveredAt.get() > MAX_CLIENT_LAG.toMillis()) {
                remove(client);
                client.emitter.complete();
            }
        }
    }

    private void dispatchStale(Client client) {
        if (!client.closed.compareAndSet(false, true)) return;
        clients.remove(client.emitter);
        clientCount.decrementAndGet();
        try {
            sender.execute(() -> {
                try {
                    client.emitter.send(SseEmitter.event().name("stale").reconnectTime(3000)
                            .data(Map.of("status", "unavailable", "reason", "Telemetry snapshot is stale.")));
                } catch (IOException | IllegalStateException ex) {
                    log.debug("Telemetry client disconnected while receiving stale notification");
                } finally {
                    client.emitter.complete();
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

    int connectedClients() { return clientCount.get(); }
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
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicLong lastDeliveredAt = new AtomicLong(System.currentTimeMillis());
        private Client(SseEmitter emitter) { this.emitter = emitter; }
    }
}
