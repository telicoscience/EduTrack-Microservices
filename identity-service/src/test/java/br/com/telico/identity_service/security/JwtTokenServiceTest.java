package br.com.telico.identity_service.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;

class JwtTokenServiceTest {

    private static final String SECRET = "edutrack-test-jwt-secret-must-be-at-least-32-bytes";

    @Test
    void issuesAndVerifiesValidJwtWithClaims() {
        JwtTokenService service = new JwtTokenService(new ObjectMapper(), SECRET, "edutrack-identity-service", 3600);
        UserAccount user = new UserAccount();
        user.setId(42L);
        user.setEmail("teacher@edutrack.local");
        user.setFullName("Prof. Helena");
        user.setRole(UserRole.TEACHER);
        user.setLinkedEntityId(7L);
        user.setSchoolCode("esc-01");

        JwtTokenService.IssuedToken issued = service.issueToken(user);
        AuthenticatedUser verified = service.verify(issued.token()).orElseThrow();

        assertThat(verified.userId()).isEqualTo("42");
        assertThat(verified.email()).isEqualTo("teacher@edutrack.local");
        assertThat(verified.fullName()).isEqualTo("Prof. Helena");
        assertThat(verified.role()).isEqualTo("TEACHER");
        assertThat(verified.linkedEntityId()).isEqualTo(7L);
        assertThat(verified.schoolCode()).isEqualTo("ESC-01");
        assertThat(verified.issuedAt()).isNotNull();
    }

    @Test
    void rejectsTamperedOrExpiredOrWrongSecretTokens() {
        ObjectMapper mapper = new ObjectMapper();
        JwtTokenService issuer = new JwtTokenService(mapper, SECRET, "edutrack-identity-service", 3600);
        JwtTokenService wrongSecret = new JwtTokenService(
                mapper, "another-secret-key-with-at-least-32-bytes-length", "edutrack-identity-service", 3600
        );
        JwtTokenService expiredIssuer = new JwtTokenService(mapper, SECRET, "edutrack-identity-service", -10);

        UserAccount user = new UserAccount();
        user.setId(1L);
        user.setEmail("student@edutrack.local");
        user.setFullName("Lucas");
        user.setRole(UserRole.STUDENT);

        String validToken = issuer.issueToken(user).token();
        char flippedLastChar = validToken.charAt(validToken.length() - 1) == 'A' ? 'B' : 'A';
        String tampered = validToken.substring(0, validToken.length() - 1) + flippedLastChar;
        String expired = expiredIssuer.issueToken(user).token();

        assertThat(issuer.verify(tampered)).isEmpty();
        assertThat(wrongSecret.verify(validToken)).isEmpty();
        assertThat(issuer.verify(expired)).isEmpty();
        assertThat(issuer.verify("not.a.valid.jwt")).isEmpty();
    }
}
