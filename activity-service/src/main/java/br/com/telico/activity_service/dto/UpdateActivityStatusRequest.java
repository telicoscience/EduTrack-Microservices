package br.com.telico.activity_service.dto;

import br.com.telico.activity_service.model.ActivityStatus;
import jakarta.validation.constraints.NotNull;

public class UpdateActivityStatusRequest {

    @NotNull(message = "status is required")
    private ActivityStatus status;

    public ActivityStatus getStatus() {
        return status;
    }

    public void setStatus(ActivityStatus status) {
        this.status = status;
    }
}
