package br.com.telico.identity_service.security;

import java.time.Instant;

public record AuthenticatedUser(
        String userId,
        String email,
        String fullName,
        String role,
        Long linkedEntityId,
        String schoolCode,
        Instant issuedAt,
        String rawToken
) {
    public boolean isManager() {
        return "MANAGER".equalsIgnoreCase(role);
    }
}
