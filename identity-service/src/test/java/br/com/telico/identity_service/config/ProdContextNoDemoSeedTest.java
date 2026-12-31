package br.com.telico.identity_service.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import br.com.telico.identity_service.repository.UserAccountRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:identity_prod_check_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "app.jwt.secret=prod-external-high-entropy-secret-value-at-least-32-bytes",
        "app.cors.allowed-origins=https://edutrack.school.edu.br"
})
@ActiveProfiles("prod")
class ProdContextNoDemoSeedTest {

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Test
    void prodProfileCreatesZeroDemoAccountsOnBoot() {
        assertEquals(0L, userAccountRepository.count());
    }
}
