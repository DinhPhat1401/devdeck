package dev.devdeck.control;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WindowsAgentClientTests {
    @Test void classifiesLostAndRejectedAcknowledgementsWithoutRetryingMedia() throws Exception {
        var calls = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/media/next", exchange -> {
            calls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            exchange.close(); // The harmless fake accepted the request; its acknowledgement is lost.
        });
        server.createContext("/internal/audio/volume", exchange -> { exchange.sendResponseHeaders(400, -1); exchange.close(); });
        server.createContext("/internal/audio", exchange -> { exchange.sendResponseHeaders(503, -1); exchange.close(); });
        server.start();
        try {
            var client = new WindowsAgentClient("noncredential-audit-test", server.getAddress().getPort());
            var lost = assertThrows(WindowsAgentClient.AgentOperationException.class, () -> client.mediaCommand("next"));
            assertTrue(lost.outcomeUnknown());
            assertEquals(1, calls.get(), "A non-idempotent command must not be retried after losing the response");
            var rejected = assertThrows(WindowsAgentClient.AgentOperationException.class,
                    () -> client.volume(new WindowsAgentClient.Volume(101)));
            assertFalse(rejected.outcomeUnknown());
            assertEquals(400, rejected.getStatusCode().value());
            assertFalse(assertThrows(WindowsAgentClient.AgentOperationException.class, client::audio).outcomeUnknown());
        } finally { server.stop(0); }
    }

    @Test void refusedConnectionIsKnownToPrecedeDispatch() throws Exception {
        int port;
        try (var reserved = new java.net.ServerSocket(0, 0, java.net.InetAddress.getLoopbackAddress())) { port = reserved.getLocalPort(); }
        var client = new WindowsAgentClient("noncredential-audit-test", port);
        assertFalse(assertThrows(WindowsAgentClient.AgentOperationException.class, () -> client.mediaCommand("next")).outcomeUnknown());
    }
}
