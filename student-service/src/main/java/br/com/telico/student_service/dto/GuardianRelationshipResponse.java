package br.com.telico.student_service.dto;

import java.time.Instant;
import java.time.LocalDate;

import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.model.GuardianAccessScope;
import br.com.telico.student_service.model.GuardianRelationshipType;
import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.model.Student;

public record GuardianRelationshipResponse(
        Long id,
        Long guardianId,
        String guardianName,
        String guardianEmail,
        Long studentId,
        String studentName,
        String studentRegistration,
        GuardianRelationshipType relationshipType,
        Boolean primaryGuardian,
        GuardianAccessScope accessScope,
        RelationshipStatus status,
        LocalDate startedAt,
        LocalDate endedAt,
        String revocationReason,
        Instant createdAt
) {
    public static GuardianRelationshipResponse from(GuardianStudentRelationship relationship) {
        Guardian guardian = relationship.getGuardian();
        Student student = relationship.getStudent();
        return new GuardianRelationshipResponse(
                relationship.getId(),
                guardian.getId(),
                guardian.getName(),
                guardian.getEmail(),
                student.getId(),
                student.getName(),
                student.getRegistration(),
                relationship.getRelationshipType(),
                relationship.getPrimaryGuardian(),
                relationship.getAccessScope(),
                relationship.getStatus(),
                relationship.getStartedAt(),
                relationship.getEndedAt(),
                relationship.getRevocationReason(),
                relationship.getCreatedAt()
        );
    }
}
