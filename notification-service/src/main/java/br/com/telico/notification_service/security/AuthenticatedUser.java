package br.com.telico.notification_service.security;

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

    public boolean isTeacher() {
        return "TEACHER".equalsIgnoreCase(role);
    }

    public boolean isStudent() {
        return "STUDENT".equalsIgnoreCase(role);
    }

    public boolean isGuardian() {
        return "GUARDIAN".equalsIgnoreCase(role);
    }
}
