package br.com.telico.api_gateway.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StructuredLoggingAndCorrelationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void structuredJsonLayoutEmitsValidJsonAndRedactsPiiAndSecrets() throws Exception {
        StructuredJsonLogLayout layout = new StructuredJsonLogLayout();
        layout.setService("api-gateway");
        layout.setEnv("test");
        layout.start();

        LoggerContext ctx = new LoggerContext();
        Logger logger = ctx.getLogger("br.com.telico.api_gateway.AuditCheck");
        LoggingEvent event = new LoggingEvent(
                Logger.FQCN,
                logger,
                Level.WARN,
                "Blocked request email=guardian@school.edu cpf=123.456.789-01 password=Secret123 Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig999",
                null,
                null
        );
        event.setMDCPropertyMap(Map.of("correlationId", "gw-corr-27-4"));

        String jsonLine = layout.doLayout(event);
        JsonNode node = MAPPER.readTree(jsonLine);

        assertEquals("WARN", node.get("level").asText());
        assertEquals("api-gateway", node.get("service").asText());
        assertEquals("test", node.get("env").asText());
        assertEquals("gw-corr-27-4", node.get("correlationId").asText());

        String msg = node.get("message").asText();
        assertFalse(msg.contains("123.456.789-01"));
        assertFalse(msg.contains("Secret123"));
        assertFalse(msg.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(msg.contains("guardian@school.edu"));
        assertTrue(msg.contains("[REDACTED"));
    }

    @Test
    void gatewayEchoesIncomingCorrelationIdAndGeneratesOneWhenMissing() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Correlation-Id", "gw-sprint27-xyz");
        ResponseEntity<String> echoed = restTemplate.exchange(
                "/actuator/health/liveness",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class
        );
        assertEquals(HttpStatus.OK, echoed.getStatusCode());
        assertEquals("gw-sprint27-xyz", echoed.getHeaders().getFirst("X-Correlation-Id"));

        ResponseEntity<String> generated = restTemplate.getForEntity("/actuator/health/liveness", String.class);
        assertEquals(HttpStatus.OK, generated.getStatusCode());
        assertNotNull(generated.getHeaders().getFirst("X-Correlation-Id"));
        assertFalse(generated.getHeaders().getFirst("X-Correlation-Id").isBlank());
    }
}
