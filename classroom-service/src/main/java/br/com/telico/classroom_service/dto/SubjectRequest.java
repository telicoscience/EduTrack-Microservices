package br.com.telico.classroom_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class SubjectRequest {

    @NotBlank(message = "code is required")
    @Size(max = 32, message = "code must have at most 32 characters")
    private String code;

    @NotBlank(message = "name is required")
    @Size(max = 120, message = "name must have at most 120 characters")
    private String name;

    @Size(max = 500, message = "description must have at most 500 characters")
    private String description;

    @Positive(message = "workloadHours must be positive")
    private Integer workloadHours;

    private Boolean active;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getWorkloadHours() {
        return workloadHours;
    }

    public void setWorkloadHours(Integer workloadHours) {
        this.workloadHours = workloadHours;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
