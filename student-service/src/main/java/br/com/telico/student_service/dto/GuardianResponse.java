package br.com.telico.student_service.dto;

import java.time.Instant;

import br.com.telico.student_service.model.Guardian;

public record GuardianResponse(
        Long id,
        String name,
        String email,
        String phone,
        String documentNumber,
        String identityUserId,
        Boolean active,
        Instant createdAt
) {
    public static GuardianResponse from(Guardian guardian) {
        return new GuardianResponse(
                guardian.getId(),
                guardian.getName(),
                guardian.getEmail(),
                guardian.getPhone(),
                guardian.getDocumentNumber(),
                guardian.getIdentityUserId(),
                guardian.getActive(),
                guardian.getCreatedAt()
        );
    }
}
