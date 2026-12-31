package br.com.telico.identity_service.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import br.com.telico.identity_service.model.AccountTokenType;
import br.com.telico.identity_service.service.LoggingAccountTokenDelivery;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class PiiRedactorAndLogSafetyTest {

    @Test
    void redactsCpfJwtBearerAndPasswordValues() {
        String raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig123 "
                + "cpf=123.456.789-01 rawCpf=12345678901 password=SuperSecret1! refreshToken=tok_abc";

        String safe = PiiRedactor.redact(raw);

        assertFalse(safe.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(safe.contains("123.456.789-01"));
        assertFalse(safe.contains("12345678901"));
        assertFalse(safe.contains("SuperSecret1!"));
        assertFalse(safe.contains("tok_abc"));
        assertTrue(safe.contains("Bearer [REDACTED]"));
        assertTrue(safe.contains("***.***.***-**"));
        assertTrue(safe.contains("password=[REDACTED]"));
        assertEquals("m***@edutrack.local", PiiRedactor.maskEmail("maria@edutrack.local"));
    }

    @Test
    void tokenDeliveryAdapterNeverLogsRawTokenOrFullEmail() {
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingAccountTokenDelivery.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            LoggingAccountTokenDelivery delivery = new LoggingAccountTokenDelivery();
            String rawSecretToken = "SECRET_SINGLE_USE_TOKEN_XYZ_999";
            delivery.deliver(42L, "guardian.private@school.edu.br", AccountTokenType.PASSWORD_RESET, rawSecretToken, Instant.now().plusSeconds(600));

            assertFalse(appender.list.isEmpty());
            String logged = appender.list.getFirst().getFormattedMessage();
            assertFalse(logged.contains(rawSecretToken), "Raw token must never appear in logs");
            assertFalse(logged.contains("guardian.private@school.edu.br"), "Full recipient email must not appear in token dispatch logs");
            assertTrue(logged.contains("userId=42"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
