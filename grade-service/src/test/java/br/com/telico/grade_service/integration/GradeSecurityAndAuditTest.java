package br.com.telico.grade_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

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

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
import br.com.telico.grade_service.client.ClassroomServiceClient;
import br.com.telico.grade_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GradeSecurityAndAuditTest {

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

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll();
        gradeRepository.deleteAll();
        policyRepository.deleteAll();

        when(studentServiceClient.getStudent(1L)).thenReturn(new StudentSummary(1L, "Lucas Demo", "2026-001", "Active"));
        when(studentServiceClient.getStudent(2L)).thenReturn(new StudentSummary(2L, "Sofia Demo", "2026-002", "Active"));
        when(classroomServiceClient.hasValidEnrollment(1L, 1L, 2026L)).thenReturn(true);
        when(classroomServiceClient.hasValidEnrollment(2L, 1L, 2026L)).thenReturn(false);

        // Activity 10 -> classroom 1, subject 100, period 2026 (assigned to teacher)
        when(activityServiceClient.getActivity(10L)).thenReturn(
                new ActivitySummary(10L, "Prova 1", "EXAM", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("2.00"), LocalDate.of(2026, 3, 15))
        );
        // Activity 11 -> classroom 1, subject 100, period 2026
        when(activityServiceClient.getActivity(11L)).thenReturn(
                new ActivitySummary(11L, "Trabalho Draft", "ASSIGNMENT", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("1.00"), LocalDate.of(2026, 4, 15))
        );
        // Activity 20 -> classroom 9, subject 200, period 2026 (NOT assigned to teacher)
        when(activityServiceClient.getActivity(20L)).thenReturn(
                new ActivitySummary(20L, "Prova Outra Disciplina", "EXAM", "PUBLISHED", 9L, 200L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("1.00"), LocalDate.of(2026, 4, 20))
        );
    }

    @Test
    void auditsActorIdentityOnGradeChangesAndEnforcesTeacherScope() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", 10L);
        String managerToken = TestJwtFactory.managerBearer();

        // Unauthenticated -> 401
        mockMvc.perform(get("/grades"))
                .andExpect(status().isUnauthorized());

        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(
                List.of(new TeachingAssignmentSummary(4L, 10L, 1L, 100L, 2026L, "ACTIVE"))
        );

        // Teacher cannot create grading policies (403)
        mockMvc.perform(post("/grading-policies")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "code": "P-1", "name": "Unauthorized", "passingScore": 6.00 }
                                """))
                .andExpect(status().isForbidden());

        // Teacher CANNOT record grade for unassigned activity 20 -> 403
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 20, "score": 8.00, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isForbidden());

        // Teacher CAN record grade for assigned activity 10 -> actor recorded in GradeHistory
        MvcResult created = mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 7.50, "status": "DRAFT", "reason": "First pass" }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long gradeId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Manager updates the grade -> second audit entry attributes MANAGER
        mockMvc.perform(put("/grades/{id}", gradeId)
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "score": 8.00, "status": "PUBLISHED", "reason": "Board review adjustment" }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/grades/{id}/history", gradeId)
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].actorUserId").value("1"))
                .andExpect(jsonPath("$[0].actorEmail").value("manager@edutrack.local"))
                .andExpect(jsonPath("$[0].actorRole").value("MANAGER"))
                .andExpect(jsonPath("$[1].actorUserId").value("201"))
                .andExpect(jsonPath("$[1].actorEmail").value("helena@edutrack.local"))
                .andExpect(jsonPath("$[1].actorRole").value("TEACHER"));
    }

    @Test
    void deniesTeacherGradeCreationForStudentOutsideAssignedClass() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", 10L);
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(
                List.of(new TeachingAssignmentSummary(4L, 10L, 1L, 100L, 2026L, "ACTIVE"))
        );

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 2, "activityId": 10, "score": 8.00, "status": "DRAFT" }
                                """))
                .andExpect(status().isForbidden());

        // An unavailable registry fails closed and does not create a grade.
        when(classroomServiceClient.hasValidEnrollment(2L, 1L, 2026L))
                .thenThrow(new ExternalServiceUnavailableException("Classroom unavailable"));
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 2, "activityId": 10, "score": 8.00, "status": "DRAFT" }
                                """))
                .andExpect(status().isServiceUnavailable());
        assertEquals(0L, gradeRepository.count());
        assertEquals(0L, historyRepository.count());
    }

    @Test
    void scopesTeacherReportCardsAndAveragesToActiveAssignments() throws Exception {
        String managerToken = TestJwtFactory.managerBearer();
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", 10L);
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(
                List.of(new TeachingAssignmentSummary(4L, 10L, 1L, 100L, 2026L, "ACTIVE"))
        );

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 8.00, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 20, "score": 2.00, "status": "DRAFT" }
                                """))
                .andExpect(status().isCreated());

        // A manager remains able to see both subjects.
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects.length()").value(2))
                .andExpect(jsonPath("$.overallAverage").value(5.00));

        // A teacher's aggregate, nested grades and subject list must all respect the assignment.
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects.length()").value(1))
                .andExpect(jsonPath("$.subjects[0].subjectId").value(100))
                .andExpect(jsonPath("$.subjects[0].grades.length()").value(1))
                .andExpect(jsonPath("$.totalGradedCount").value(1))
                .andExpect(jsonPath("$.overallAverage").value(8.00));
        mockMvc.perform(get("/grades/student/1/average?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradedCount").value(1))
                .andExpect(jsonPath("$.average").value(8.00));
        mockMvc.perform(get("/grades/student/1/average?academicPeriodId=2026&subjectId=200")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradedCount").value(0))
                .andExpect(jsonPath("$.average").isEmpty());

        // Removing the teaching assignment removes the previously visible grades.
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(List.of());
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects.length()").value(0))
                .andExpect(jsonPath("$.totalGradedCount").value(0))
                .andExpect(jsonPath("$.overallAverage").isEmpty());
    }

    @Test
    void restrictsStudentAndGuardianToOwnPublishedGradesAndEnforcesRevocation() throws Exception {
        String managerToken = TestJwtFactory.managerBearer();
        String studentToken = TestJwtFactory.bearer("301", "lucas@edutrack.local", "Lucas Demo", "STUDENT", 1L);
        String guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria Demo", "GUARDIAN", 1L);

        // Seed 1 PUBLISHED grade and 1 DRAFT grade for student 1
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 9.00, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 11, "score": 4.00, "status": "DRAFT" }
                                """))
                .andExpect(status().isCreated());

        // Student 1 sees ONLY PUBLISHED grades even when requesting publishedOnly=false
        when(studentServiceClient.getCurrentStudentId()).thenReturn(1L);
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026&publishedOnly=false")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedOnly").value(true))
                .andExpect(jsonPath("$.totalGradedCount").value(1))
                .andExpect(jsonPath("$.overallAverage").value(9.00));

        // Student 1 CANNOT view student 2, CANNOT view audit history, CANNOT post grades
        mockMvc.perform(get("/report-cards/student/2?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/grades/student/1/history")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 20, "score": 10.00 }
                                """))
                .andExpect(status().isForbidden());

        // Guardian actively linked to student 1 sees PUBLISHED report card only
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(1L));
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026&publishedOnly=false")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedOnly").value(true))
                .andExpect(jsonPath("$.totalGradedCount").value(1));

        // Guardian CANNOT view unlinked student 2
        mockMvc.perform(get("/report-cards/student/2?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        // After relationship revocation (student-service returns empty active set), guardian is immediately blocked (403)
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of());
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());
    }
}
