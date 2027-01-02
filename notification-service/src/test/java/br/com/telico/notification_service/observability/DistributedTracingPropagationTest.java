package br.com.telico.notification_service.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;

@SpringBootTest
@AutoConfigureObservability
@ActiveProfiles("test")
class DistributedTracingPropagationTest {

    @Autowired
    private Tracer tracer;

    @Value("${spring.rabbitmq.listener.simple.observation-enabled:false}")
    private boolean listenerObservationEnabled;

    @Value("${spring.rabbitmq.template.observation-enabled:false}")
    private boolean templateObservationEnabled;

    @Test
    void otelTracerAndRabbitMqObservationAreEnabled() {
        assertThat(listenerObservationEnabled).isTrue();
        assertThat(templateObservationEnabled).isTrue();

        Span span = tracer.nextSpan().name("notification-consume-test").start();
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            assertThat(span.context().traceId()).matches("^[0-9a-f]{32}$");
            assertThat(span.context().spanId()).matches("^[0-9a-f]{16}$");
        } finally {
            span.end();
        }
    }
}
