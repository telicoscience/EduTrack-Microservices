package br.com.telico.identity_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.RefreshSessionRepository;
import br.com.telico.identity_service.repository.UserAccountRepository;
import br.com.telico.identity_service.service.AuthService;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginLockoutAndAuditIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RefreshSessionRepository refreshSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserAccount teacher;

    @BeforeEach
    void setup() {
        refreshSessionRepository.deleteAll();
        userAccountRepository.deleteAll();

        teacher = new UserAccount();
        teacher.setEmail("lockout.teacher@edutrack.local");
        teacher.setFullName("Prof. Lockout");
        teacher.setPasswordHash(passwordEncoder.encode("CorrectPass1!"));
        teacher.setRole(UserRole.TEACHER);
        teacher.setActive(true);
        teacher.setActivated(true);
        teacher = userAccountRepository.saveAndFlush(teacher);
    }

    @Test
    void fiveFailedAttemptsTriggerTemporaryLockoutAuditAndRecoverAfterExpiry() throws Exception {
        Logger auditLogger = (Logger) LoggerFactory.getLogger(AuthService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        auditLogger.addAppender(appender);

        try {
            // Attempts 1..4 fail with 401
            for (int i = 1; i <= 4; i++) {
                mockMvc.perform(post("/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"email": "lockout.teacher@edutrack.local", "password": "WrongPassword9!"}
                                        """))
                        .andExpect(status().isUnauthorized());
            }

            // 5th consecutive failure locks the account with 429 + Retry-After
            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "lockout.teacher@edutrack.local", "password": "WrongPassword9!"}
                                    """))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().exists("Retry-After"))
                    .andExpect(jsonPath("$.retryAfterSeconds").isNumber());

            // Even the correct password is blocked while lockout window is active
            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "lockout.teacher@edutrack.local", "password": "CorrectPass1!"}
                                    """))
                    .andExpect(status().isTooManyRequests());

            // Audit log recorded LOGIN_LOCKED with masked email and zero raw password
            List<String> messages = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertTrue(messages.stream().anyMatch(m -> m.contains("[SECURITY_AUDIT]") && m.contains("event=LOGIN_LOCKED")));
            assertTrue(messages.stream().noneMatch(m -> m.contains("WrongPassword9!") || m.contains("CorrectPass1!")));
            assertFalse(messages.stream().anyMatch(m -> m.contains("lockout.teacher@edutrack.local")));

            // Simulate lockout window expiration -> login succeeds and resets failure counter
            UserAccount reloaded = userAccountRepository.findById(teacher.getId()).orElseThrow();
            reloaded.setLockedUntil(Instant.now().minusSeconds(5));
            userAccountRepository.saveAndFlush(reloaded);

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "lockout.teacher@edutrack.local", "password": "CorrectPass1!"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isNotEmpty());

            UserAccount afterSuccess = userAccountRepository.findById(teacher.getId()).orElseThrow();
            assertEquals(0, afterSuccess.getFailedLoginAttempts());
        } finally {
            auditLogger.detachAppender(appender);
        }
    }
}
