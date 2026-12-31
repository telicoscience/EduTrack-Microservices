package br.com.telico.identity_service.dto;

import java.time.Instant;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt,
        String refreshToken,
        Instant refreshExpiresAt,
        UserProfileResponse user
) {
}
