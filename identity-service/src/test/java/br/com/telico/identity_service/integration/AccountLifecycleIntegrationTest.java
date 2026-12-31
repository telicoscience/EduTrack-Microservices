package br.com.telico.identity_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.identity_service.model.AccountToken;
import br.com.telico.identity_service.model.AccountTokenType;
import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.AccountTokenRepository;
import br.com.telico.identity_service.repository.UserAccountRepository;
import br.com.telico.identity_service.security.TokenHashUtil;
import br.com.telico.identity_service.service.AccountTokenDeliveryPort;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountLifecycleIntegrationTest {

    @TestConfiguration
    static class CapturingDeliveryConfig {
        @Bean
        @Primary
        CapturingTokenDelivery capturingTokenDelivery() {
            return new CapturingTokenDelivery();
        }
    }

    static class CapturingTokenDelivery implements AccountTokenDeliveryPort {
        private final Map<String, String> lastTokens = new ConcurrentHashMap<>();

        @Override
        public void deliver(Long userId, String recipientEmail, AccountTokenType type, String rawToken, Instant expiresAt) {
            lastTokens.put(type.name() + ":" + recipientEmail, rawToken);
        }

        String get(AccountTokenType type, String email) {
            return lastTokens.get(type.name() + ":" + email);
        }

        void clear() {
            lastTokens.clear();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private AccountTokenRepository accountTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CapturingTokenDelivery tokenDelivery;

    private String managerToken;

    @BeforeEach
    void setup() throws Exception {
        accountTokenRepository.deleteAll();
        userAccountRepository.deleteAll();
        tokenDelivery.clear();

        UserAccount manager = new UserAccount();
        manager.setEmail("director@edutrack.local");
        manager.setFullName("Director Ana");
        manager.setPasswordHash(passwordEncoder.encode("Director123!"));
        manager.setRole(UserRole.MANAGER);
        manager.setActive(true);
        manager.setActivated(true);
        userAccountRepository.saveAndFlush(manager);

        managerToken = loginAndExtractToken("director@edutrack.local", "Director123!");
    }

    @Test
    void inviteActivateReplayRejectionAndPasswordChangeWorkEndToEnd() throws Exception {
        // 1. Manager invites new teacher without setting plaintext password
        mockMvc.perform(post("/auth/users/invite")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "invited.teacher@edutrack.local",
                                  "fullName": "Prof. Carlos",
                                  "role": "TEACHER",
                                  "linkedEntityId": 42,
                                  "schoolCode": "ESC-01"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.activated").value(false))
                .andExpect(jsonPath("$.user.schoolCode").value("ESC-01"))
                .andExpect(jsonPath("$.deliveryStatus").value("QUEUED"));

        String activationToken = tokenDelivery.get(AccountTokenType.ACTIVATION, "invited.teacher@edutrack.local");
        assertNotNull(activationToken);

        // Verify stored token is SHA-256 hashed, never plaintext
        AccountToken stored = accountTokenRepository.findAll().getFirst();
        assertNotEquals(activationToken, stored.getTokenHash());
        assertEquals(TokenHashUtil.sha256Hex(activationToken), stored.getTokenHash());

        // 2. Weak password rejected during activation (400)
        mockMvc.perform(post("/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", activationToken,
                                "password", "weak"
                        ))))
                .andExpect(status().isBadRequest());

        // 3. Valid activation succeeds
        mockMvc.perform(post("/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", activationToken,
                                "password", "StrongPass1!"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activated").value(true));

        // 4. Replaying the single-use activation token is rejected (400)
        mockMvc.perform(post("/auth/activate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", activationToken,
                                "password", "AnotherStrong1!"
                        ))))
                .andExpect(status().isBadRequest());

        // 5. Activated user can sign in and change password
        String teacherToken = loginAndExtractToken("invited.teacher@edutrack.local", "StrongPass1!");

        // Wrong current password rejected (401)
        mockMvc.perform(post("/auth/password/change")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "WrongPassword1!",
                                  "newPassword": "RotatedPass2!"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // Weak new password rejected (400)
        mockMvc.perform(post("/auth/password/change")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "StrongPass1!",
                                  "newPassword": "short"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Valid password change succeeds and old password no longer works
        mockMvc.perform(post("/auth/password/change")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "StrongPass1!",
                                  "newPassword": "RotatedPass2!"
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "invited.teacher@edutrack.local", "password": "StrongPass1!"}
                                """))
                .andExpect(status().isUnauthorized());

        assertNotNull(loginAndExtractToken("invited.teacher@edutrack.local", "RotatedPass2!"));
    }

    @Test
    void passwordRecoveryPreventsEnumerationEnforcesExpiryAndBlocksDeactivatedUsers() throws Exception {
        UserAccount student = new UserAccount();
        student.setEmail("student.recovery@edutrack.local");
        student.setFullName("Student Maria");
        student.setPasswordHash(passwordEncoder.encode("InitialPass1!"));
        student.setRole(UserRole.STUDENT);
        student.setActive(true);
        student.setActivated(true);
        UserAccount savedStudent = userAccountRepository.saveAndFlush(student);

        // 1. Existing and non-existing emails return identical 202 response (anti-enumeration)
        MvcResult existingRes = mockMvc.perform(post("/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student.recovery@edutrack.local"}
                                """))
                .andExpect(status().isAccepted())
                .andReturn();

        MvcResult unknownRes = mockMvc.perform(post("/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "nobody@edutrack.local"}
                                """))
                .andExpect(status().isAccepted())
                .andReturn();

        assertEquals(existingRes.getResponse().getContentAsString(), unknownRes.getResponse().getContentAsString());

        String resetToken = tokenDelivery.get(AccountTokenType.PASSWORD_RESET, "student.recovery@edutrack.local");
        assertNotNull(resetToken);

        // 2. Expired token returns 410 Gone
        AccountToken entity = accountTokenRepository
                .findByTokenHashAndType(TokenHashUtil.sha256Hex(resetToken), AccountTokenType.PASSWORD_RESET)
                .orElseThrow();
        entity.setExpiresAt(Instant.now().minusSeconds(60));
        accountTokenRepository.saveAndFlush(entity);

        mockMvc.perform(post("/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", resetToken,
                                "newPassword", "RecoveredPass1!"
                        ))))
                .andExpect(status().isGone());

        // 3. Request fresh token, reset password, and verify single-use replay rejection
        mockMvc.perform(post("/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student.recovery@edutrack.local"}
                                """))
                .andExpect(status().isAccepted());

        String freshToken = tokenDelivery.get(AccountTokenType.PASSWORD_RESET, "student.recovery@edutrack.local");
        mockMvc.perform(post("/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", freshToken,
                                "newPassword", "RecoveredPass2!"
                        ))))
                .andExpect(status().isOk());

        // Replay rejected (400)
        mockMvc.perform(post("/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", freshToken,
                                "newPassword", "RecoveredPass3!"
                        ))))
                .andExpect(status().isBadRequest());

        assertNotNull(loginAndExtractToken("student.recovery@edutrack.local", "RecoveredPass2!"));

        // 4. Deactivated user cannot sign in or reset password
        mockMvc.perform(patch("/auth/users/" + savedStudent.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        tokenDelivery.clear();
        mockMvc.perform(post("/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student.recovery@edutrack.local"}
                                """))
                .andExpect(status().isAccepted());
        assertFalse(tokenDelivery.get(AccountTokenType.PASSWORD_RESET, "student.recovery@edutrack.local") != null);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student.recovery@edutrack.local", "password": "RecoveredPass2!"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
