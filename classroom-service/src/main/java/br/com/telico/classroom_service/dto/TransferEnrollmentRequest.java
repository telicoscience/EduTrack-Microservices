package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class TransferEnrollmentRequest {

    @NotNull(message = "targetClassroomId is required")
    @Positive(message = "targetClassroomId must be positive")
    private Long targetClassroomId;

    private LocalDate transferDate;

    @Size(max = 300, message = "reason must have at most 300 characters")
    private String reason;

    public Long getTargetClassroomId() {
        return targetClassroomId;
    }

    public void setTargetClassroomId(Long targetClassroomId) {
        this.targetClassroomId = targetClassroomId;
    }

    public LocalDate getTransferDate() {
        return transferDate;
    }

    public void setTransferDate(LocalDate transferDate) {
        this.transferDate = transferDate;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
