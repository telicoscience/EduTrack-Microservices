package br.com.telico.api_gateway.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability
@ActiveProfiles("test")
class DistributedTracingPropagationTest {

    private static HttpServer mockDownstream;
    private static int mockPort;
    private static final AtomicReference<String> LAST_TRACEPARENT = new AtomicReference<>();
    private static final AtomicReference<String> LAST_CORRELATION_ID = new AtomicReference<>();

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeAll
    static void startMockDownstream() throws IOException {
        mockDownstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockPort = mockDownstream.getAddress().getPort();
        mockDownstream.createContext("/", exchange -> {
            LAST_TRACEPARENT.set(exchange.getRequestHeaders().getFirst("traceparent"));
            LAST_CORRELATION_ID.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            byte[] bytes = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockDownstream.start();
    }

    @AfterAll
    static void stopMockDownstream() {
        if (mockDownstream != null) {
            mockDownstream.stop(0);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("services.grade.base-url", () -> "http://127.0.0.1:" + mockPort);
        registry.add("management.tracing.sampling.probability", () -> "1.0");
    }

    @Test
    void propagatesIncomingW3cTraceparentAndCorrelationIdToDownstreamService() {
        LAST_TRACEPARENT.set(null);
        LAST_CORRELATION_ID.set(null);

        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        String incomingTraceparent = "00-" + traceId + "-00f067aa0ba902b7-01";

        HttpHeaders headers = new HttpHeaders();
        headers.set("traceparent", incomingTraceparent);
        headers.set("X-Correlation-Id", "corr-trace-e2e-27-5");

        ResponseEntity<Map> response = restTemplate.exchange(
                "/api/grades",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("corr-trace-e2e-27-5", LAST_CORRELATION_ID.get());

        String forwardedTraceparent = LAST_TRACEPARENT.get();
        assertNotNull(forwardedTraceparent, "Gateway must forward W3C traceparent header to downstream services");
        assertTrue(
                forwardedTraceparent.startsWith("00-" + traceId + "-"),
                "Forwarded traceparent must preserve incoming traceId, got: " + forwardedTraceparent
        );
    }

    @Test
    void generatesW3cTraceparentAndCorrelationIdWhenMissing() {
        LAST_TRACEPARENT.set(null);
        LAST_CORRELATION_ID.set(null);

        ResponseEntity<Map> response = restTemplate.getForEntity("/api/grades", Map.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());

        String forwardedTraceparent = LAST_TRACEPARENT.get();
        assertNotNull(forwardedTraceparent);
        assertTrue(
                forwardedTraceparent.matches("^00-[0-9a-f]{32}-[0-9a-f]{16}-0[01]$"),
                "Expected valid W3C traceparent, got: " + forwardedTraceparent
        );
        assertNotNull(LAST_CORRELATION_ID.get());
        assertEquals(response.getHeaders().getFirst("X-Correlation-Id"), LAST_CORRELATION_ID.get());
    }
}
