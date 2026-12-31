package br.com.telico.identity_service.security;

import java.util.regex.Pattern;

/**
 * Redacts personal identifiers and authentication secrets before text reaches logs or diagnostics (Sprint 25 — #70).
 */
public final class PiiRedactor {

    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT_PATTERN =
            Pattern.compile("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+");
    private static final Pattern CPF_FORMATTED_PATTERN =
            Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b");
    private static final Pattern CPF_DIGITS_PATTERN =
            Pattern.compile("\\b\\d{11}\\b");
    private static final Pattern SECRET_KV_PATTERN =
            Pattern.compile("(?i)(password|passwordHash|secret|refreshToken|accessToken|token)\\s*[=:]\\s*[^\\s,;}\"']+");

    private PiiRedactor() {
    }

    public static String redact(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String sanitized = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        sanitized = JWT_PATTERN.matcher(sanitized).replaceAll("[REDACTED_JWT]");
        sanitized = CPF_FORMATTED_PATTERN.matcher(sanitized).replaceAll("***.***.***-**");
        sanitized = CPF_DIGITS_PATTERN.matcher(sanitized).replaceAll("[REDACTED_CPF]");
        sanitized = SECRET_KV_PATTERN.matcher(sanitized).replaceAll("$1=[REDACTED]");
        return sanitized;
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "[empty]";
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
