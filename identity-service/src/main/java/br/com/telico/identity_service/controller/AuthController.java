package br.com.telico.identity_service.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.identity_service.dto.CreateUserRequest;
import br.com.telico.identity_service.dto.LinkEntityRequest;
import br.com.telico.identity_service.dto.LoginRequest;
import br.com.telico.identity_service.dto.LoginResponse;
import br.com.telico.identity_service.dto.UserProfileResponse;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.security.AuthenticatedUser;
import br.com.telico.identity_service.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth")
@Tag(name = "Identity & Authentication", description = "JWT login, current user profile, and manager user administration")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/health")
    @Operation(summary = "Service health check")
    public Map<String, String> health() {
        return Map.of("service", "identity-service", "status", "UP");
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password", description = "Returns a signed HS256 Bearer JWT and user profile.")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    @Operation(summary = "Get authenticated user profile")
    public UserProfileResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return authService.findById(Long.parseLong(principal.userId()));
    }

    @GetMapping("/users")
    @Operation(summary = "List user accounts (MANAGER only)")
    public List<UserProfileResponse> listUsers(@RequestParam(required = false) UserRole role) {
        return authService.listUsers(role);
    }

    @PostMapping("/users")
    @Operation(summary = "Create a user account (MANAGER only)")
    public ResponseEntity<UserProfileResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.createUser(request));
    }

    @PatchMapping("/users/{id}/link")
    @Operation(summary = "Update linked academic entity ID (MANAGER only)")
    public UserProfileResponse updateLinkedEntity(
            @PathVariable Long id,
            @RequestBody LinkEntityRequest request
    ) {
        return authService.updateLinkedEntity(id, request.getLinkedEntityId());
    }

    @PatchMapping("/users/{id}/deactivate")
    @Operation(summary = "Deactivate a user account (MANAGER only)")
    public UserProfileResponse deactivate(@PathVariable Long id) {
        return authService.deactivate(id);
    }
}
