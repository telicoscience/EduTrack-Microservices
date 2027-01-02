package br.com.telico.api_gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GatewayActuatorProbesTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Test
    void healthLivenessAndReadinessReturnUpWithoutDetails() {
        ResponseEntity<Map> health = restTemplate.getForEntity("/actuator/health", Map.class);
        assertEquals(HttpStatus.OK, health.getStatusCode());
        assertNotNull(health.getBody());
        assertEquals("UP", health.getBody().get("status"));
        assertFalse(health.getBody().containsKey("components"));

        ResponseEntity<Map> liveness = restTemplate.getForEntity("/actuator/health/liveness", Map.class);
        assertEquals(HttpStatus.OK, liveness.getStatusCode());
        assertEquals("UP", liveness.getBody().get("status"));

        ResponseEntity<Map> readiness = restTemplate.getForEntity("/actuator/health/readiness", Map.class);
        assertEquals(HttpStatus.OK, readiness.getStatusCode());
        assertEquals("UP", readiness.getBody().get("status"));
    }

    @Test
    void readinessDegradationKeepsLivenessUp() {
        try {
            AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.REFUSING_TRAFFIC);

            ResponseEntity<Map> readiness = restTemplate.getForEntity("/actuator/health/readiness", Map.class);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, readiness.getStatusCode());
            assertEquals("OUT_OF_SERVICE", readiness.getBody().get("status"));

            ResponseEntity<Map> liveness = restTemplate.getForEntity("/actuator/health/liveness", Map.class);
            assertEquals(HttpStatus.OK, liveness.getStatusCode());
            assertEquals("UP", liveness.getBody().get("status"));
        } finally {
            AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.ACCEPTING_TRAFFIC);
        }
    }

    @Test
    void sensitiveActuatorEndpointsAndPublicApiActuatorRoutesAreNotExposed() {
        assertEquals(HttpStatus.NOT_FOUND, restTemplate.getForEntity("/actuator/env", String.class).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, restTemplate.getForEntity("/actuator/beans", String.class).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, restTemplate.getForEntity("/actuator/heapdump", String.class).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, restTemplate.getForEntity("/api/actuator/health", String.class).getStatusCode());
    }
}
