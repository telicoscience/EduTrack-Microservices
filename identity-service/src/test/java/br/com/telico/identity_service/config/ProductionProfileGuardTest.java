package br.com.telico.identity_service.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionProfileGuardTest {

    @Test
    void prodProfileRejectsDefaultDevJwtSecret() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProductionSecurityProfileGuard guard = new ProductionSecurityProfileGuard(
                env,
                ProductionSecurityProfileGuard.KNOWN_DEV_JWT_SECRET,
                false,
                "https://edutrack.school.edu.br"
        );
        assertThrows(IllegalStateException.class, guard::validate);
    }

    @Test
    void prodProfileRejectsDemoUserBootstrapping() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProductionSecurityProfileGuard guard = new ProductionSecurityProfileGuard(
                env,
                "prod-external-high-entropy-secret-value-at-least-32-bytes",
                true,
                "https://edutrack.school.edu.br"
        );
        assertThrows(IllegalStateException.class, guard::validate);
    }

    @Test
    void prodProfileRejectsLocalhostOrHttpCorsOrigin() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProductionSecurityProfileGuard guard = new ProductionSecurityProfileGuard(
                env,
                "prod-external-high-entropy-secret-value-at-least-32-bytes",
                false,
                "http://localhost:5173"
        );
        assertThrows(IllegalStateException.class, guard::validate);
    }

    @Test
    void prodProfileAcceptsExternalSecretAndHttpsCors() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProductionSecurityProfileGuard guard = new ProductionSecurityProfileGuard(
                env,
                "prod-external-high-entropy-secret-value-at-least-32-bytes",
                false,
                "https://edutrack.school.edu.br,https://boletim.school.edu.br"
        );
        assertDoesNotThrow(guard::validate);
    }
}
