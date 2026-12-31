package br.com.telico.identity_service.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import br.com.telico.identity_service.exception.BusinessRuleException;

class PasswordPolicyAndTokenTest {

    @Test
    void acceptsStrongPassword() {
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate("EduTrack2026!"));
    }

    @Test
    void rejectsEmptyShortAndWeakPasswords() {
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate(""));
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate("Ab1!"));
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate("alllowercase1!"));
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate("ALLUPPERCASE1!"));
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate("NoDigitsHere!"));
        assertThrows(BusinessRuleException.class, () -> PasswordPolicyValidator.validate("NoSpecial123"));
    }

    @Test
    void hashesTokensDeterministicallyWithoutStoringPlaintext() {
        String raw1 = TokenHashUtil.generateOpaqueToken();
        String raw2 = TokenHashUtil.generateOpaqueToken();
        String hash1 = TokenHashUtil.sha256Hex(raw1);
        String hash2 = TokenHashUtil.sha256Hex(raw2);

        assertEquals(64, hash1.length());
        assertNotEquals(raw1, hash1);
        assertNotEquals(hash1, hash2);
        assertEquals(hash1, TokenHashUtil.sha256Hex(raw1));
    }
}
