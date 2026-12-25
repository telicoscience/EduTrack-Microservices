package br.com.telico.grade_service.integration;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.grade_service.client.ClassroomServiceClient;
import br.com.telico.grade_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LearningAnalyticsIntegrationAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private GradeHistoryRepository gradeHistoryRepository;

    @Autowired
    private GradingPolicyRepository gradingPolicyRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    @BeforeEach
    void setUp() {
        gradeHistoryRepository.deleteAll();
        gradeRepository.deleteAll();
        gradingPolicyRepository.deleteAll();

        // Classroom 1, Subject 10, Period 1 & 2 (Student 100)
        saveGrade(100L, 1L, 1L, 10L, 1L, new BigDecimal("6.00"), GradeStatus.PUBLISHED);
        saveGrade(100L, 2L, 1L, 10L, 2L, new BigDecimal("8.50"), GradeStatus.PUBLISHED);
        saveGrade(100L, 3L, 1L, 10L, 2L, new BigDecimal("4.00"), GradeStatus.DRAFT);

        // Classroom 2, Subject 20, Period 1 (Student 200 — unassigned for teacher)
        saveGrade(200L, 4L, 2L, 20L, 1L, new BigDecimal("9.50"), GradeStatus.PUBLISHED);
        saveGrade(200L, 5L, 2L, 20L, 1L, null, GradeStatus.DRAFT);
    }

    @Test
    void shouldRequireAuthenticationAndExposeAnalyticsOpenApiPaths() throws Exception {
        mockMvc.perform(get("/analytics/overview"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/analytics/overview']").exists())
                .andExpect(jsonPath("$.paths['/analytics/data-quality']").exists())
                .andExpect(jsonPath("$.paths['/analytics/students/{studentId}/trends']").exists());
    }

    @Test
    void shouldBlockStudentsAndGuardiansFromInstitutionalAnalyticsOverviewAndDataQuality() throws Exception {
        String studentJwt = TestJwtFactory.bearer("10", "student@edutrack.local", "Lucas", "STUDENT", 100L);
        String guardianJwt = TestJwtFactory.bearer("20", "guardian@edutrack.local", "Maria", "GUARDIAN", 1L);

        mockMvc.perform(get("/analytics/overview").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/analytics/data-quality").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/analytics/overview").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/analytics/data-quality").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowManagerFullAnalyticsAndScopeTeacherToActiveAssignments() throws Exception {
        // Manager sees all 5 records (4 graded, 1 missing)
        mockMvc.perform(get("/analytics/overview").header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerRole").value("MANAGER"))
                .andExpect(jsonPath("$.totalRecords").value(5))
                .andExpect(jsonPath("$.gradedCount").value(4))
                .andExpect(jsonPath("$.missingCount").value(1))
                .andExpect(jsonPath("$.dataQuality.qualityStatus").value("NEEDS_ATTENTION"));

        // Teacher assigned only to (classroom=1, subject=10, period=1 and period=2) sees only student 100's 3 records
        String teacherJwt = TestJwtFactory.bearer("30", "teacher@edutrack.local", "Prof. Carlos", "TEACHER", 5L);
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(List.of(
                new TeachingAssignmentSummary(1L, 5L, 1L, 10L, 1L, "ACTIVE"),
                new TeachingAssignmentSummary(2L, 5L, 1L, 10L, 2L, "ACTIVE")
        ));

        mockMvc.perform(get("/analytics/overview").header(HttpHeaders.AUTHORIZATION, teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerRole").value("TEACHER"))
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.distinctStudents").value(1));

        mockMvc.perform(get("/analytics/data-quality").header(HttpHeaders.AUTHORIZATION, teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.unpublishedDraftCount").value(1));
    }

    @Test
    void shouldEnforceStudentAndGuardianBoundariesOnStudentProgressTrends() throws Exception {
        String studentJwt = TestJwtFactory.bearer("10", "student@edutrack.local", "Lucas", "STUDENT", 100L);
        when(studentServiceClient.getCurrentStudentId()).thenReturn(100L);

        // Student sees only own PUBLISHED grades (6.00 -> 8.50 = IMPROVING; DRAFT 4.00 excluded!)
        mockMvc.perform(get("/analytics/students/100/trends").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedOnly").value(true))
                .andExpect(jsonPath("$.overallTrendDirection").value("IMPROVING"))
                .andExpect(jsonPath("$.dataQuality.totalRecords").value(2));

        // Student cannot read another student's trends
        mockMvc.perform(get("/analytics/students/200/trends").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());

        // Guardian sees active dependent 100, loses access immediately when revoked
        String guardianJwt = TestJwtFactory.bearer("20", "guardian@edutrack.local", "Maria", "GUARDIAN", 1L);
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(100L));
        mockMvc.perform(get("/analytics/students/100/trends").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedOnly").value(true))
                .andExpect(jsonPath("$.overallTrendDirection").value("IMPROVING"));

        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of());
        mockMvc.perform(get("/analytics/students/100/trends").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isForbidden());
    }

    private void saveGrade(
            Long studentId,
            Long activityId,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            BigDecimal score,
            GradeStatus status
    ) {
        Grade g = new Grade();
        g.setStudentId(studentId);
        g.setActivityId(activityId);
        g.setClassroomId(classroomId);
        g.setSubjectId(subjectId);
        g.setAcademicPeriodId(academicPeriodId);
        g.setActivityTitle("Activity " + activityId);
        g.setActivityType("EXAM");
        g.setActivityMaxScore(new BigDecimal("10.00"));
        g.setActivityWeight(BigDecimal.ONE);
        g.setScore(score);
        g.setStatus(status);
        gradeRepository.saveAndFlush(g);
    }
}
