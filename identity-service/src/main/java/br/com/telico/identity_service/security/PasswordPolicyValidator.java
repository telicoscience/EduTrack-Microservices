package br.com.telico.identity_service.security;

import br.com.telico.identity_service.exception.BusinessRuleException;

/**
 * Enforces minimum password strength for activation, password change, and recovery flows.
 */
public final class PasswordPolicyValidator {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 128;

    private PasswordPolicyValidator() {
    }

    public static void validate(String password) {
        if (password == null || password.isBlank()) {
            throw new BusinessRuleException("Password must not be empty");
        }
        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            throw new BusinessRuleException("Password must be between 8 and 128 characters long");
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else if (!Character.isWhitespace(c)) {
                hasSpecial = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new BusinessRuleException(
                    "Password must include at least one uppercase letter, one lowercase letter, one digit, and one special character");
        }
    }
}
