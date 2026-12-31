package br.com.telico.identity_service.config;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.UserAccountRepository;

@Component
public class IdentityBootstrapInitializer implements CommandLineRunner {

    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final boolean bootstrapEnabled;

    public IdentityBootstrapInitializer(
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment,
            @Value("${app.security.bootstrap-demo-users:false}") boolean bootstrapEnabled
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.bootstrapEnabled = bootstrapEnabled;
    }

    @Override
    public void run(String... args) {
        if (environment.acceptsProfiles(Profiles.of("prod")) || !bootstrapEnabled || userRepository.count() > 0) {
            return;
        }
        seed("manager@edutrack.local", "Coord. Marina Silva", "Manager123!", UserRole.MANAGER, null);
        seed("teacher@edutrack.local", "Prof. Helena Costa", "Teacher123!", UserRole.TEACHER, 1L);
        seed("student@edutrack.local", "Lucas Almeida", "Student123!", UserRole.STUDENT, 1L);
        seed("guardian@edutrack.local", "Maria Almeida", "Guardian123!", UserRole.GUARDIAN, 1L);
    }

    private void seed(String email, String fullName, String rawPassword, UserRole role, Long linkedEntityId) {
        Instant now = Instant.now();
        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setLinkedEntityId(linkedEntityId);
        user.setActive(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userRepository.save(user);
    }
}
