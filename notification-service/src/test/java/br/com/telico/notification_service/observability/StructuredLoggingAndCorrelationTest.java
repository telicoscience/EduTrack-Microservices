package br.com.telico.notification_service.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StructuredLoggingAndCorrelationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void structuredJsonLayoutEmitsValidJsonAndRedactsPiiAndSecrets() throws Exception {
        StructuredJsonLogLayout layout = new StructuredJsonLogLayout();
        layout.setService("notification-service");
        layout.setEnv("test");
        layout.start();

        LoggerContext ctx = new LoggerContext();
        Logger logger = ctx.getLogger("br.com.telico.notification_service.AuditCheck");
        LoggingEvent event = new LoggingEvent(
                Logger.FQCN,
                logger,
                Level.INFO,
                "User student@school.edu cpf=123.456.789-01 raw=12345678901 password=SuperSecret99 Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig12345",
                null,
                null
        );
        event.setMDCPropertyMap(Map.of(
                "correlationId", "corr-test-27-4",
                "traceId", "0123456789abcdef0123456789abcdef",
                "spanId", "0123456789abcdef"
        ));

        String jsonLine = layout.doLayout(event);
        JsonNode node = MAPPER.readTree(jsonLine);

        assertThat(node.get("timestamp").asText()).isNotBlank();
        assertThat(node.get("level").asText()).isEqualTo("INFO");
        assertThat(node.get("service").asText()).isEqualTo("notification-service");
        assertThat(node.get("env").asText()).isEqualTo("test");
        assertThat(node.get("correlationId").asText()).isEqualTo("corr-test-27-4");
        assertThat(node.get("traceId").asText()).isEqualTo("0123456789abcdef0123456789abcdef");

        String msg = node.get("message").asText();
        assertThat(msg)
                .doesNotContain("123.456.789-01")
                .doesNotContain("12345678901")
                .doesNotContain("SuperSecret99")
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9")
                .doesNotContain("student@school.edu")
                .contains("[REDACTED");
    }

    @Test
    void correlationIdHeaderIsPropagatedOrGeneratedOnHttpRequests() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness").header("X-Correlation-Id", "corr-sprint27-abc"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-sprint27-abc"));

        MvcResult generated = mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(generated.getResponse().getHeader("X-Correlation-Id")).isNotBlank();
    }
}
