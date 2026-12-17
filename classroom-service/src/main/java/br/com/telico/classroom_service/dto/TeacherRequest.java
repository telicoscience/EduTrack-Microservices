package br.com.telico.classroom_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class TeacherRequest {

    @NotBlank(message = "employeeCode is required")
    @Size(max = 32, message = "employeeCode must have at most 32 characters")
    private String employeeCode;

    @NotBlank(message = "name is required")
    @Size(max = 150, message = "name must have at most 150 characters")
    private String name;

    @NotBlank(message = "email is required")
    @Email(message = "email must be valid")
    @Size(max = 160, message = "email must have at most 160 characters")
    private String email;

    @Size(max = 120, message = "specialization must have at most 120 characters")
    private String specialization;

    @Size(max = 100, message = "identityUserId must have at most 100 characters")
    private String identityUserId;

    private Boolean active;

    public String getEmployeeCode() {
        return employeeCode;
    }

    public void setEmployeeCode(String employeeCode) {
        this.employeeCode = employeeCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getSpecialization() {
        return specialization;
    }

    public void setSpecialization(String specialization) {
        this.specialization = specialization;
    }

    public String getIdentityUserId() {
        return identityUserId;
    }

    public void setIdentityUserId(String identityUserId) {
        this.identityUserId = identityUserId;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
