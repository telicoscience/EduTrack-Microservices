package br.com.telico.student_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class StudentPostgresTCIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("student_tc_db")
            .withUsername("tc_user")
            .withPassword("tc_pass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.show-sql", () -> "false");
        registry.add("app.jwt.secret", () -> "edutrack-dev-jwt-secret-change-in-production-min-32-bytes");
        registry.add("app.jwt.issuer", () -> "edutrack-identity-service");
        registry.add("app.messaging.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GuardianStudentRelationshipRepository relationshipRepository;

    @Autowired
    private GuardianRepository guardianRepository;

    @Autowired
    private StudentRepository studentRepository;

    @BeforeEach
    void setUp() {
        relationshipRepository.deleteAll();
        guardianRepository.deleteAll();
        studentRepository.deleteAll();
    }

    @Test
    void enforcesPostgresUniqueActiveGuardianKeyRevocationHistoryAndFkProtection() throws Exception {
        String manager = TestJwtFactory.managerBearer();

        MvcResult studentRes = mockMvc.perform(post("/students")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Sofia Postgres",
                                  "cpf": "00000000123",
                                  "registration": "2026-PG1",
                                  "grade": "8th Grade",
                                  "classGroup": "A",
                                  "shift": "Morning",
                                  "status": "Active",
                                  "guardianName": "Carlos Postgres",
                                  "averageScore": 8.5,
                                  "attendanceRate": 96.0
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Long studentId = objectMapper.readTree(studentRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult guardianRes = mockMvc.perform(post("/guardians")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Carlos Postgres",
                                  "email": "CARLOS.PG@edutrack.local",
                                  "phone": "11999990011"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("carlos.pg@edutrack.local"))
                .andReturn();
        Long guardianId = objectMapper.readTree(guardianRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate normalized email rejected
        mockMvc.perform(post("/guardians")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Carlos Duplicate",
                                  "email": "carlos.pg@edutrack.local",
                                  "phone": "11999990012"
                                }
                                """))
                .andExpect(status().isConflict());

        // Create relationship
        MvcResult relRes = mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "FATHER",
                                  "primaryGuardian": true,
                                  "accessScope": "READ_ONLY_REPORT_CARD"
                                }
                                """.formatted(guardianId, studentId)))
                .andExpect(status().isCreated())
                .andReturn();
        Long relId = objectMapper.readTree(relRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate active link violates unique active_relationship_key
        mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "FATHER",
                                  "primaryGuardian": false,
                                  "accessScope": "READ_ONLY_REPORT_CARD"
                                }
                                """.formatted(guardianId, studentId)))
                .andExpect(status().isConflict());

        // PostgreSQL FK prevents deleting student with existing relationship history
        mockMvc.perform(delete("/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isConflict());

        // Revoke clears active key while preserving row; new active link can then be created
        mockMvc.perform(patch("/guardian-relationships/{id}/revoke", relId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Guardian custody update\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));

        mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "FATHER",
                                  "primaryGuardian": true,
                                  "accessScope": "READ_ONLY_REPORT_CARD"
                                }
                                """.formatted(guardianId, studentId)))
                .andExpect(status().isCreated());

        assertThat(relationshipRepository.count()).isEqualTo(2);
    }
}
