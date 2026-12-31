package br.com.telico.identity_service.integration;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.RefreshSessionRepository;
import br.com.telico.identity_service.repository.UserAccountRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RefreshSessionRepository refreshSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserAccount manager;
    private UserAccount teacher;

    @BeforeEach
    void setup() {
        refreshSessionRepository.deleteAll();
        userAccountRepository.deleteAll();

        manager = new UserAccount();
        manager.setEmail("manager.session@edutrack.local");
        manager.setFullName("Manager Session");
        manager.setPasswordHash(passwordEncoder.encode("Manager123!"));
        manager.setRole(UserRole.MANAGER);
        manager.setActive(true);
        manager.setActivated(true);
        manager = userAccountRepository.saveAndFlush(manager);

        teacher = new UserAccount();
        teacher.setEmail("teacher.session@edutrack.local");
        teacher.setFullName("Teacher Session");
        teacher.setPasswordHash(passwordEncoder.encode("Teacher123!"));
        teacher.setRole(UserRole.TEACHER);
        teacher.setLinkedEntityId(7L);
        teacher.setActive(true);
        teacher.setActivated(true);
        teacher = userAccountRepository.saveAndFlush(teacher);
    }

    @Test
    void refreshRotatesTokensAndDetectsReplayByRevokingEntireSessionFamily() throws Exception {
        JsonNode login1 = login("teacher.session@edutrack.local", "Teacher123!");
        String refresh1 = login1.get("refreshToken").asText();
        assertNotNull(refresh1);

        // Rotate refresh1 -> refresh2
        MvcResult refreshRes = mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode login2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String refresh2 = login2.get("refreshToken").asText();
        assertNotEquals(refresh1, refresh2);

        // Reusing already-rotated refresh1 triggers reuse detection (401) and revokes family including refresh2
        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh1))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh2))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAndDeactivationImmediatelyRevokeSessionsAndRejectProtectedCalls() throws Exception {
        JsonNode managerLogin = login("manager.session@edutrack.local", "Manager123!");
        String managerToken = managerLogin.get("accessToken").asText();

        JsonNode teacherLogin = login("teacher.session@edutrack.local", "Teacher123!");
        String teacherAccess = teacherLogin.get("accessToken").asText();
        String teacherRefresh = teacherLogin.get("refreshToken").asText();

        // Logout revokes the refresh session immediately
        mockMvc.perform(post("/auth/logout")
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", teacherRefresh))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", teacherRefresh))))
                .andExpect(status().isUnauthorized());

        // Sign in again, then manager deactivates the teacher -> both /auth/me and /auth/refresh return 401 immediately
        JsonNode teacherLogin2 = login("teacher.session@edutrack.local", "Teacher123!");
        String teacherAccess2 = teacherLogin2.get("accessToken").asText();
        String teacherRefresh2 = teacherLogin2.get("refreshToken").asText();

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + teacherAccess2))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/auth/users/" + teacher.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + teacherAccess2))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", teacherRefresh2))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAllInvalidatesExistingAccessTokenAndRefreshSessions() throws Exception {
        JsonNode teacherLogin = login("teacher.session@edutrack.local", "Teacher123!");
        String access = teacherLogin.get("accessToken").asText();
        String refresh = teacherLogin.get("refreshToken").asText();

        mockMvc.perform(post("/auth/logout-all")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh))))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
