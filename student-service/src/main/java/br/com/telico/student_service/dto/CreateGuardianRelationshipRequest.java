package br.com.telico.student_service.dto;

import java.time.LocalDate;

import br.com.telico.student_service.model.GuardianAccessScope;
import br.com.telico.student_service.model.GuardianRelationshipType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CreateGuardianRelationshipRequest {

    @NotNull(message = "guardianId is required")
    @Positive(message = "guardianId must be positive")
    private Long guardianId;

    @NotNull(message = "studentId is required")
    @Positive(message = "studentId must be positive")
    private Long studentId;

    @NotNull(message = "relationshipType is required")
    private GuardianRelationshipType relationshipType;

    private Boolean primaryGuardian;

    private GuardianAccessScope accessScope;

    private LocalDate startedAt;

    public Long getGuardianId() {
        return guardianId;
    }

    public void setGuardianId(Long guardianId) {
        this.guardianId = guardianId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public GuardianRelationshipType getRelationshipType() {
        return relationshipType;
    }

    public void setRelationshipType(GuardianRelationshipType relationshipType) {
        this.relationshipType = relationshipType;
    }

    public Boolean getPrimaryGuardian() {
        return primaryGuardian;
    }

    public void setPrimaryGuardian(Boolean primaryGuardian) {
        this.primaryGuardian = primaryGuardian;
    }

    public GuardianAccessScope getAccessScope() {
        return accessScope;
    }

    public void setAccessScope(GuardianAccessScope accessScope) {
        this.accessScope = accessScope;
    }

    public LocalDate getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDate startedAt) {
        this.startedAt = startedAt;
    }
}
