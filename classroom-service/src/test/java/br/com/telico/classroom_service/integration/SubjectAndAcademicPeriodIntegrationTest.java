package br.com.telico.classroom_service.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SubjectAndAcademicPeriodIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository teachingAssignmentRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private AcademicPeriodRepository academicPeriodRepository;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        teachingAssignmentRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();
    }

    @Test
    void shouldManageSubjectLifecycleAndEnforceUniqueness() throws Exception {
        String body = """
                {
                  "code": "mat-101",
                  "name": "Mathematics",
                  "description": "Core algebra and geometry",
                  "workloadHours": 80
                }
                """;

        MvcResult created = mockMvc.perform(post("/subjects")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("MAT-101"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/subjects")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(delete("/subjects/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/subjects?activeOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldReturnValidationErrorsForInvalidSubject() throws Exception {
        mockMvc.perform(post("/subjects")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "code": "", "name": "", "workloadHours": -5 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fields.code").exists())
                .andExpect(jsonPath("$.fields.name").exists())
                .andExpect(jsonPath("$.fields.workloadHours").exists());
    }

    @Test
    void shouldManageAcademicPeriodLifecycleAndValidateDates() throws Exception {
        mockMvc.perform(post("/academic-periods")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "2026-BAD",
                                  "name": "Invalid Period",
                                  "schoolYear": 2026,
                                  "periodType": "SEMESTER",
                                  "startDate": "2026-07-01",
                                  "endDate": "2026-02-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Business rule violation"));

        MvcResult created = mockMvc.perform(post("/academic-periods")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "2026-b1",
                                  "name": "1st Bimester 2026",
                                  "schoolYear": 2026,
                                  "periodType": "BIMESTER",
                                  "startDate": "2026-02-02",
                                  "endDate": "2026-04-30",
                                  "schoolCode": "SCHOOL-NORTH"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("2026-B1"))
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andReturn();

        JsonNode json = objectMapper.readTree(created.getResponse().getContentAsString());
        Long id = json.get("id").asLong();

        mockMvc.perform(patch("/academic-periods/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "ACTIVE" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/academic-periods?schoolYear=2026&status=ACTIVE")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}
