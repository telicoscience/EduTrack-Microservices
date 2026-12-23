package br.com.telico.identity_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.UserAccountRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IdentityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserAccount manager;
    private UserAccount teacher;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        manager = createAccount("manager@edutrack.local", "Coord. Marina", "Manager123!", UserRole.MANAGER, null);
        teacher = createAccount("teacher@edutrack.local", "Prof. Helena", "Teacher123!", UserRole.TEACHER, 10L);
    }

    @Test
    void loginIssuesJwtAndMeReturnsProfileWithoutPasswordHash() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "MANAGER@edutrack.local",
                                  "password": "Manager123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("manager@edutrack.local"))
                .andExpect(jsonPath("$.user.role").value("MANAGER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = json.get("accessToken").asText();

        mockMvc.perform(get("/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(manager.getId()))
                .andExpect(jsonPath("$.email").value("manager@edutrack.local"))
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }

    @Test
    void rejectsInvalidCredentialsAndUnauthenticatedRequests() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "manager@edutrack.local",
                                  "password": "WrongPassword!"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/auth/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesManagerOnlyUserAdministrationAndDeactivationBlocksLogin() throws Exception {
        String managerToken = loginAndGetToken("manager@edutrack.local", "Manager123!");
        String teacherToken = loginAndGetToken("teacher@edutrack.local", "Teacher123!");

        mockMvc.perform(get("/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "student@edutrack.local",
                                  "fullName": "Lucas",
                                  "password": "Student123!",
                                  "role": "STUDENT",
                                  "linkedEntityId": 5
                                }
                                """))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post("/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "student@edutrack.local",
                                  "fullName": "Lucas Almeida",
                                  "password": "Student123!",
                                  "role": "STUDENT",
                                  "linkedEntityId": 5
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.linkedEntityId").value(5))
                .andReturn();

        long createdId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate email rejected with 409
        mockMvc.perform(post("/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "STUDENT@edutrack.local",
                                  "fullName": "Duplicate",
                                  "password": "Student123!",
                                  "role": "STUDENT"
                                }
                                """))
                .andExpect(status().isConflict());

        // Deactivate user and verify subsequent login fails with 401
        mockMvc.perform(patch("/auth/users/{id}/deactivate", createdId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "student@edutrack.local",
                                  "password": "Student123!"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        assertThat(teacher.getRole()).isEqualTo(UserRole.TEACHER);
    }

    @Test
    void openApiDocsAreAccessibleAndDeclareBearerAuth() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/auth/login']").exists());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private UserAccount createAccount(String email, String name, String rawPassword, UserRole role, Long linkedEntityId) {
        Instant now = Instant.now();
        UserAccount account = new UserAccount();
        account.setEmail(email);
        account.setFullName(name);
        account.setPasswordHash(passwordEncoder.encode(rawPassword));
        account.setRole(role);
        account.setLinkedEntityId(linkedEntityId);
        account.setActive(true);
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        return userRepository.save(account);
    }
}
