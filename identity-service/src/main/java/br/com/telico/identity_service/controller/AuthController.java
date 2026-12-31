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

import br.com.telico.identity_service.dto.ActivateAccountRequest;
import br.com.telico.identity_service.dto.ChangePasswordRequest;
import br.com.telico.identity_service.dto.CreateUserRequest;
import br.com.telico.identity_service.dto.ForgotPasswordRequest;
import br.com.telico.identity_service.dto.InviteUserRequest;
import br.com.telico.identity_service.dto.InviteUserResponse;
import br.com.telico.identity_service.dto.LinkEntityRequest;
import br.com.telico.identity_service.dto.LoginRequest;
import br.com.telico.identity_service.dto.LoginResponse;
import br.com.telico.identity_service.dto.LogoutRequest;
import br.com.telico.identity_service.dto.RefreshTokenRequest;
import br.com.telico.identity_service.dto.ResetPasswordRequest;
import br.com.telico.identity_service.dto.UserProfileResponse;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.security.AuthenticatedUser;
import br.com.telico.identity_service.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth")
@Tag(name = "Identity & Authentication", description = "JWT login, account lifecycle, password recovery, and manager administration")
public class AuthController {

    private static final String GENERIC_RECOVERY_MESSAGE =
            "If an active account exists for this email, password recovery instructions have been queued.";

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
    @Operation(summary = "Authenticate with email and password", description = "Returns a signed HS256 Bearer JWT, rotating refresh token, and user profile.")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a fresh access JWT")
    public LoginResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the current refresh session family")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestBody(required = false) LogoutRequest request
    ) {
        Long userId = principal != null ? Long.parseLong(principal.userId()) : null;
        String refreshToken = request != null ? request.getRefreshToken() : null;
        authService.logout(refreshToken, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke all active sessions for the authenticated user")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AuthenticatedUser principal) {
        authService.logoutAll(Long.parseLong(principal.userId()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/activate")
    @Operation(summary = "Activate an invited user account using a single-use token")
    public UserProfileResponse activate(@Valid @RequestBody ActivateAccountRequest request) {
        return authService.activateAccount(request);
    }

    @PostMapping("/password/change")
    @Operation(summary = "Change password for the currently authenticated user")
    public Map<String, String> changePassword(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changePassword(Long.parseLong(principal.userId()), request);
        return Map.of("message", "Password updated successfully");
    }

    @PostMapping("/password/forgot")
    @Operation(summary = "Request a password recovery token (always returns 202 to prevent account enumeration)")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.requestPasswordReset(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("message", GENERIC_RECOVERY_MESSAGE));
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Reset password using an unexpired single-use recovery token")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return Map.of("message", "Password has been reset successfully");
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

    @PostMapping("/users/invite")
    @Operation(summary = "Invite a user account with a single-use activation token (MANAGER only)")
    public ResponseEntity<InviteUserResponse> inviteUser(@Valid @RequestBody InviteUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.inviteUser(request));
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
