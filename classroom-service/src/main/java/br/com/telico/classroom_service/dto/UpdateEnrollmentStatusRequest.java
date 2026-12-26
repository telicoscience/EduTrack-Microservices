package br.com.telico.classroom_service.dto;

import br.com.telico.classroom_service.model.EnrollmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class UpdateEnrollmentStatusRequest {

    @NotNull(message = "status is required")
    private EnrollmentStatus status;

    @Size(max = 300, message = "reason must have at most 300 characters")
    private String reason;

    public EnrollmentStatus getStatus() {
        return status;
    }

    public void setStatus(EnrollmentStatus status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
