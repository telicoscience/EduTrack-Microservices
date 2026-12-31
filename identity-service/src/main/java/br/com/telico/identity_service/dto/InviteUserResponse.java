package br.com.telico.identity_service.dto;

import java.time.Instant;

public record InviteUserResponse(
        UserProfileResponse user,
        Instant activationExpiresAt,
        String deliveryStatus
) {
}
