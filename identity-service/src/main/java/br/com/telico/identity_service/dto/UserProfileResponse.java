package br.com.telico.identity_service.dto;

import java.time.Instant;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;

public record UserProfileResponse(
        Long id,
        String email,
        String fullName,
        UserRole role,
        Long linkedEntityId,
        String schoolCode,
        boolean active,
        boolean activated,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserProfileResponse from(UserAccount user) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getLinkedEntityId(),
                user.getSchoolCode(),
                user.isActive(),
                user.isActivated(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
