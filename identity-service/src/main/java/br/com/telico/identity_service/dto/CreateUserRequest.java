package br.com.telico.identity_service.dto;

import br.com.telico.identity_service.model.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CreateUserRequest {

    @NotBlank(message = "is required")
    @Email(message = "must be a valid email")
    @Size(max = 160, message = "must have at most 160 characters")
    private String email;

    @NotBlank(message = "is required")
    @Size(max = 160, message = "must have at most 160 characters")
    private String fullName;

    @NotBlank(message = "is required")
    @Size(min = 8, max = 128, message = "must be between 8 and 128 characters")
    private String password;

    @NotNull(message = "is required")
    private UserRole role;

    private Long linkedEntityId;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    public Long getLinkedEntityId() {
        return linkedEntityId;
    }

    public void setLinkedEntityId(Long linkedEntityId) {
        this.linkedEntityId = linkedEntityId;
    }
}
