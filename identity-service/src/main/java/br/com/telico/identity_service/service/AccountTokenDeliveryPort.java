package br.com.telico.identity_service.service;

import java.time.Instant;

import br.com.telico.identity_service.model.AccountTokenType;

/**
 * Pluggable delivery boundary for account activation and password reset tokens.
 * External transactional email providers belong to later infrastructure sprints;
 * implementations must NEVER log raw tokens in production logs.
 */
public interface AccountTokenDeliveryPort {

    void deliver(Long userId, String recipientEmail, AccountTokenType type, String rawToken, Instant expiresAt);
}
