package br.com.telico.grade_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class GradePostgresTCIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("grade_tc_db")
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
    private GradeHistoryRepository historyRepository;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private GradingPolicyRepository policyRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ActivityServiceClient activityServiceClient;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll();
        gradeRepository.deleteAll();
        policyRepository.deleteAll();

        when(studentServiceClient.getStudent(1L)).thenReturn(
                new StudentSummary(1L, "Lucas Postgres", "2026-PG01", "Active")
        );
        when(activityServiceClient.getActivity(10L)).thenReturn(
                new ActivitySummary(10L, "Prova PG", "EXAM", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("2.00"), LocalDate.of(2026, 3, 15))
        );
    }

    @Test
    void enforcesOptimisticLockingUniqueConstraintExcusedDefaultAnd503RollbackOnPostgres16() throws Exception {
        String manager = TestJwtFactory.managerBearer();

        MvcResult created = mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1,
                                  "activityId": 10,
                                  "score": 8.5,
                                  "status": "DRAFT",
                                  "reason": "Initial PG test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.excused").value(false))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString());
        Long gradeId = createdJson.get("id").asLong();
        long initialVersion = createdJson.get("version").asLong();

        // Duplicate (studentId, activityId) rejected by PostgreSQL unique constraint
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1,
                                  "activityId": 10,
                                  "score": 9.0,
                                  "status": "DRAFT"
                                }
                                """))
                .andExpect(status().isConflict());

        // Valid update advances version
        mockMvc.perform(put("/grades/{id}", gradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 9.25,
                                  "status": "PUBLISHED",
                                  "reason": "Published on PG16",
                                  "expectedVersion": %d
                                }
                                """.formatted(initialVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // Stale expectedVersion triggers optimistic locking 409 and preserves 9.25
        mockMvc.perform(put("/grades/{id}", gradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 4.0,
                                  "status": "PUBLISHED",
                                  "expectedVersion": %d
                                }
                                """.formatted(initialVersion)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/grades/{id}", gradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(9.25));

        assertThat(historyRepository.count()).isEqualTo(2);

        // Downstream 503 leaves grade count untouched
        when(studentServiceClient.getStudent(500L))
                .thenThrow(new ExternalServiceUnavailableException("student-service down"));

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 500,
                                  "activityId": 10,
                                  "score": 7.0,
                                  "status": "DRAFT"
                                }
                                """))
                .andExpect(status().isServiceUnavailable());

        assertThat(gradeRepository.count()).isEqualTo(1);
    }
}
