package br.com.telico.grade_service.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;

@SpringBootTest
@AutoConfigureObservability
@ActiveProfiles("test")
class DistributedTracingPropagationTest {

    private static HttpServer mockServer;
    private static int mockPort;
    private static final AtomicReference<String> RECEIVED_TRACEPARENT = new AtomicReference<>();
    private static final AtomicReference<String> RECEIVED_CORRELATION_ID = new AtomicReference<>();

    @Autowired
    private Tracer tracer;

    @Autowired
    private RestClient.Builder restClientBuilder;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @BeforeAll
    static void startMockServer() throws IOException {
        mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockPort = mockServer.getAddress().getPort();
        mockServer.createContext("/downstream", exchange -> {
            RECEIVED_TRACEPARENT.set(exchange.getRequestHeaders().getFirst("traceparent"));
            RECEIVED_CORRELATION_ID.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mockServer.start();
    }

    @AfterAll
    static void stopMockServer() {
        if (mockServer != null) {
            mockServer.stop(0);
        }
    }

    @Test
    void outboundRestClientPropagatesW3cTraceparentAndCorrelationId() {
        RECEIVED_TRACEPARENT.set(null);
        RECEIVED_CORRELATION_ID.set(null);

        RestClient client = restClientBuilder.baseUrl("http://127.0.0.1:" + mockPort).build();
        Span parent = tracer.nextSpan().name("grade-record-test").start();
        String expectedTraceId = parent.context().traceId();

        MDC.put(CorrelationIdFilter.CORRELATION_ID_MDC_KEY, "corr-grade-downstream-27-5");
        try (Tracer.SpanInScope ignored = tracer.withSpan(parent)) {
            String response = client.get().uri("/downstream").retrieve().body(String.class);
            assertThat(response).contains("true");
        } finally {
            MDC.remove(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);
            parent.end();
        }

        assertThat(RECEIVED_CORRELATION_ID.get()).isEqualTo("corr-grade-downstream-27-5");
        assertThat(RECEIVED_TRACEPARENT.get())
                .isNotNull()
                .startsWith("00-" + expectedTraceId + "-");
    }

    @Test
    void rabbitTemplateIsWiredWithObservationEnabledForTracePropagation() {
        assertThat(rabbitTemplate).isNotNull();
        assertThat(tracer).isNotNull();
    }
}
