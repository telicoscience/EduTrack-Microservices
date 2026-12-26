package br.com.telico.student_service.dto;

import jakarta.validation.constraints.Size;

public class RevokeGuardianRelationshipRequest {

    @Size(max = 300, message = "reason must have at most 300 characters")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
