package br.com.telico.grade_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GradeReportsExportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private GradingPolicyRepository policyRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    private String managerToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        gradeRepository.deleteAll();
        policyRepository.deleteAll();
        managerToken = TestJwtFactory.bearer("mgr-1", "manager@edutrack.local", "Director", "MANAGER", null);
        studentToken = TestJwtFactory.bearer("stu-88", "student88@edutrack.local", "=Student <script>", "STUDENT", 88L);
        when(studentServiceClient.getStudent(88L))
                .thenReturn(new StudentSummary(88L, "=Student <script>", "2026-0088", "ACTIVE"));
        when(studentServiceClient.getCurrentStudentId()).thenReturn(88L);
    }

    @Test
    void exportsStudentReportCardCsvAndHtmlWithFormulaEscapingHtmlEscapingAndPublishedOnlyRbac() throws Exception {
        // Published grade (visible to student)
        gradeRepository.saveAndFlush(buildGrade(88L, 3001L, 10L, 5L, 101L, "8.50", GradeStatus.PUBLISHED));
        // Draft grade in another subject (must NOT leak to student)
        gradeRepository.saveAndFlush(buildGrade(88L, 3002L, 10L, 99L, 101L, "2.00", GradeStatus.DRAFT));

        // CSV export for STUDENT neutralizes formula-like student name and omits DRAFT subject 99
        mockMvc.perform(get("/report-cards/student/88/export")
                        .param("format", "csv")
                        .param("publishedOnly", "false")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andExpect(content().string(containsString("LGPD minimized report")))
                .andExpect(content().string(containsString("'=Student <script>")))
                .andExpect(content().string(containsString(",5,")))
                .andExpect(content().string(not(containsString(",99,"))));

        // HTML export escapes <script> and uses semantic table tags
        mockMvc.perform(get("/report-cards/student/88/export")
                        .param("format", "html")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".html")))
                .andExpect(content().string(containsString("<caption>Resumo por disciplina</caption>")))
                .andExpect(content().string(containsString("<th scope=\"col\">")))
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>"))));

        // Accessible PDF export returns valid PDF 1.4 with metadata, branding, pagination, template version & disclaimer
        mockMvc.perform(get("/report-cards/student/88/export")
                        .param("format", "pdf")
                        .param("schoolName", "Escola Municipal Horizonte")
                        .param("lang", "pt-BR")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/pdf")))
                .andExpect(header().string("Content-Disposition", containsString("edutrack-report-card-88.pdf")))
                .andExpect(content().string(containsString("%PDF-1.4")))
                .andExpect(content().string(containsString("/Lang (pt-BR)")))
                .andExpect(content().string(containsString("/Title (Student Academic Report Card")))
                .andExpect(content().string(containsString("Escola Municipal Horizonte")))
                .andExpect(content().string(containsString("EduTrack Template v1.0 | Page 1 of 1")))
                .andExpect(content().string(containsString("not an officially signed legal academic transcript")))
                .andExpect(content().string(not(containsString("S#99"))));
    }

    @Test
    void buildsAndExportsClassroomOperationsReportWithRecoveryAndMissingGradesAndEnforcesRbac() throws Exception {
        // Student 88: low score -> recovery queue
        gradeRepository.saveAndFlush(buildGrade(88L, 4001L, 20L, 5L, 101L, "4.00", GradeStatus.PUBLISHED));
        // Student 89: missing score (null) + draft -> missing grades list
        Grade missing = buildGrade(89L, 4002L, 20L, 5L, 101L, null, GradeStatus.DRAFT);
        gradeRepository.saveAndFlush(missing);

        // STUDENT is forbidden from classroom operations report
        mockMvc.perform(get("/report-cards/classroom/20/operations")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        // MANAGER gets structured JSON report with recovery & missing queues
        mockMvc.perform(get("/report-cards/classroom/20/operations")
                        .param("academicPeriodId", "101")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classroomId").value(20))
                .andExpect(jsonPath("$.totalStudentsEvaluated").value(2))
                .andExpect(jsonPath("$.recoveryCount").value(1))
                .andExpect(jsonPath("$.missingGradeStudentCount").value(1))
                .andExpect(jsonPath("$.recoveryQueue", hasSize(1)))
                .andExpect(jsonPath("$.missingGrades", hasSize(1)))
                .andExpect(jsonPath("$.privacyNotice", containsString("LGPD minimized")));

        // CSV and HTML exports work cleanly for MANAGER
        mockMvc.perform(get("/report-cards/classroom/20/operations/export")
                        .param("format", "csv")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("edutrack-classroom-report-20.csv")))
                .andExpect(content().string(containsString("LGPD minimized report")));

        mockMvc.perform(get("/report-cards/classroom/20/operations/export")
                        .param("format", "html")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<caption>Desempenho e recuperação</caption>")));
    }

    private Grade buildGrade(Long studentId, Long activityId, Long classroomId, Long subjectId, Long periodId, String score, GradeStatus status) {
        Grade g = new Grade();
        g.setStudentId(studentId);
        g.setActivityId(activityId);
        g.setClassroomId(classroomId);
        g.setSubjectId(subjectId);
        g.setAcademicPeriodId(periodId);
        g.setActivityTitle("Activity " + activityId);
        g.setActivityType("EXAM");
        g.setActivityMaxScore(new BigDecimal("10.00"));
        g.setActivityWeight(BigDecimal.ONE);
        g.setScore(score != null ? new BigDecimal(score) : null);
        g.setStatus(status);
        g.setRecordedAt(Instant.now());
        g.setUpdatedAt(Instant.now());
        return g;
    }
}
