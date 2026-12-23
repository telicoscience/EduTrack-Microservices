package br.com.telico.identity_service.security;

public record AuthenticatedUser(
        String userId,
        String email,
        String fullName,
        String role,
        Long linkedEntityId,
        String rawToken
) {
    public boolean isManager() {
        return "MANAGER".equalsIgnoreCase(role);
    }
}
