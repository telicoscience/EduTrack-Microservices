package br.com.telico.activity_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import br.com.telico.activity_service.client.ClassroomServiceClient;
import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.ClassroomSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.exception.ExternalServiceUnavailableException;
import br.com.telico.activity_service.repository.ActivityRepository;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ActivityPostgresTCIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("activity_tc_db")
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
    private ActivityRepository activityRepository;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();
    }

    @Test
    void persistsActivityOnPostgres16AndRejectsCleanlyOnClassroomService503() throws Exception {
        when(classroomServiceClient.getClassroom(1L)).thenReturn(
                new ClassroomSummary(1L, "A", "8th Grade", 2026, "Morning", "SCH-01")
        );
        when(classroomServiceClient.getSubject(2L)).thenReturn(
                new SubjectSummary(2L, "MAT-101", "Mathematics", true)
        );
        when(classroomServiceClient.getAcademicPeriod(3L)).thenReturn(
                new AcademicPeriodSummary(3L, "2026-B1", "1st Term", 2026,
                        LocalDate.of(2026, 2, 1), LocalDate.of(2026, 4, 30), "ACTIVE")
        );
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "ACTIVE")
        );

        String manager = TestJwtFactory.managerBearer();
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Prova PostgreSQL 16",
                                  "description": "Testcontainers schema check",
                                  "type": "EXAM",
                                  "maxScore": 10.0,
                                  "weight": 2.0,
                                  "dueDate": "2026-03-20",
                                  "classroomId": 1,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "teachingAssignmentId": 4
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Prova PostgreSQL 16"));

        assertThat(activityRepository.count()).isEqualTo(1);

        // Downstream classroom-service unavailable -> 503 with zero extra rows persisted
        when(classroomServiceClient.getClassroom(99L))
                .thenThrow(new ExternalServiceUnavailableException("classroom-service down"));

        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Should Not Persist",
                                  "type": "QUIZ",
                                  "maxScore": 10.0,
                                  "weight": 1.0,
                                  "dueDate": "2026-03-25",
                                  "classroomId": 99,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "teachingAssignmentId": 4
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        assertThat(activityRepository.count()).isEqualTo(1);
    }
}
