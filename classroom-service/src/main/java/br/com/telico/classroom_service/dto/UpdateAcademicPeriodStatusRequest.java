package br.com.telico.classroom_service.dto;

import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import jakarta.validation.constraints.NotNull;

public class UpdateAcademicPeriodStatusRequest {

    @NotNull(message = "status is required")
    private AcademicPeriodStatus status;

    public AcademicPeriodStatus getStatus() {
        return status;
    }

    public void setStatus(AcademicPeriodStatus status) {
        this.status = status;
    }
}
