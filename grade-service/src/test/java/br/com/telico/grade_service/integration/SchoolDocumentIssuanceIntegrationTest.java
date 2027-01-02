package br.com.telico.grade_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.IssuedSchoolDocumentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchoolDocumentIssuanceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private GradeRepository gradeRepository;
    @Autowired private IssuedSchoolDocumentRepository documentRepository;
    @MockitoBean private StudentServiceClient studentServiceClient;

    private String managerToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        documentRepository.deleteAll();
        gradeRepository.deleteAll();
        managerToken = TestJwtFactory.bearer("mgr-1", "manager@edutrack.local", "Director", "MANAGER", null);
        studentToken = TestJwtFactory.bearer("stu-55", "student55@edutrack.local", "Clara Secret", "STUDENT", 55L);
        when(studentServiceClient.getStudent(55L))
                .thenReturn(new StudentSummary(55L, "Clara Secret", "2026-0055", "ACTIVE"));
        when(studentServiceClient.getCurrentStudentId()).thenReturn(55L);

        gradeRepository.saveAndFlush(buildGrade(55L, 7001L, 10L, 5L, 101L, "9.00", GradeStatus.PUBLISHED));
        gradeRepository.saveAndFlush(buildGrade(55L, 7002L, 10L, 99L, 101L, "1.00", GradeStatus.DRAFT));
    }

    @Test
    void issuesAllSixTaggedPdfDocumentTypesVerifiesPubliclyWithoutPiiAndBlocksDraftLeakage() throws Exception {
        // Student cannot issue official documents (403)
        mockMvc.perform(post("/report-cards/documents/issue")
                        .header(HttpHeaders.AUTHORIZATION, studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "documentType": "TRANSCRIPT", "studentId": 55, "schoolName": "E.M. Horizonte" }
                                """))
                .andExpect(status().isForbidden());

        for (String docType : List.of(
                "TRANSCRIPT", "ENROLLMENT_DECLARATION", "ATTENDANCE_DECLARATION",
                "TRANSFER_DECLARATION", "COMPLETION_DECLARATION", "FINAL_MINUTES"
        )) {
            String body = "FINAL_MINUTES".equals(docType)
                    ? """
                      { "documentType": "FINAL_MINUTES", "classroomId": 10, "schoolName": "E.M. Horizonte" }
                      """
                    : """
                      { "documentType": "%s", "studentId": 55, "schoolName": "E.M. Horizonte" }
                      """.formatted(docType);

            MvcResult issued = mockMvc.perform(post("/report-cards/documents/issue")
                            .header(HttpHeaders.AUTHORIZATION, managerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.documentType").value(docType))
                    .andExpect(jsonPath("$.verificationCode").isNotEmpty())
                    .andReturn();
            String code = objectMapper.readTree(issued.getResponse().getContentAsString()).get("verificationCode").asText();

            // Tagged PDF download checks %PDF-1.4, /StructTreeRoot, /Lang, /DisplayDocTitle, code & zero DRAFT subject 99
            mockMvc.perform(get("/report-cards/documents/" + code + "/pdf")
                            .header(HttpHeaders.AUTHORIZATION, managerToken))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", containsString("application/pdf")))
                    .andExpect(content().string(containsString("%PDF-1.4")))
                    .andExpect(content().string(containsString("/StructTreeRoot")))
                    .andExpect(content().string(containsString("/Lang (pt-BR)")))
                    .andExpect(content().string(containsString("/DisplayDocTitle true")))
                    .andExpect(content().string(containsString(code)))
                    .andExpect(content().string(not(containsString("Subject #99"))));

            // Public verification returns authenticity metadata without exposing student full name
            mockMvc.perform(get("/report-cards/documents/verify/" + code))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.valid").value(true))
                    .andExpect(jsonPath("$.documentType").value(docType))
                    .andExpect(content().string(not(containsString("Clara Secret"))));
        }

        // Tampered / unknown verification code returns 404
        mockMvc.perform(get("/report-cards/documents/verify/EDT-2026-TAMPERED"))
                .andExpect(status().isNotFound());
    }

    private Grade buildGrade(Long studentId, Long activityId, Long classroomId, Long subjectId, Long periodId, String score, GradeStatus status) {
        Grade g = new Grade();
        g.setStudentId(studentId);
        g.setActivityId(activityId);
        g.setClassroomId(classroomId);
        g.setSubjectId(subjectId);
        g.setAcademicPeriodId(periodId);
        g.setActivityTitle("Exam " + activityId);
        g.setActivityType("EXAM");
        g.setActivityMaxScore(new BigDecimal("10.00"));
        g.setActivityWeight(BigDecimal.ONE);
        g.setScore(new BigDecimal(score));
        g.setStatus(status);
        g.setRecordedAt(Instant.now());
        g.setUpdatedAt(Instant.now());
        return g;
    }
}
