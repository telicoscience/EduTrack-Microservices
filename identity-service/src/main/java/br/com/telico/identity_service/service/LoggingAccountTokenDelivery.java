package br.com.telico.identity_service.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import br.com.telico.identity_service.model.AccountTokenType;

/**
 * Default non-paid delivery adapter: logs safe delivery metadata only (never raw tokens or passwords).
 */
@Component
public class LoggingAccountTokenDelivery implements AccountTokenDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingAccountTokenDelivery.class);

    @Override
    public void deliver(Long userId, String recipientEmail, AccountTokenType type, String rawToken, Instant expiresAt) {
        log.info("[ACCOUNT_TOKEN_DISPATCH] type={} userId={} expiresAt={}", type, userId, expiresAt);
    }
}
