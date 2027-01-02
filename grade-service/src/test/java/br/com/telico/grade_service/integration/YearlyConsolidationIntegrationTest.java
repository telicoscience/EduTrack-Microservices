package br.com.telico.grade_service.integration;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.RoundingStrategy;
import br.com.telico.grade_service.model.ScaleMode;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class YearlyConsolidationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private GradingPolicyRepository policyRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    private String managerToken;

    @BeforeEach
    void setUp() {
        gradeRepository.deleteAll();
        policyRepository.deleteAll();
        managerToken = TestJwtFactory.bearer("manager-1", "manager@edutrack.local", "Principal", "MANAGER", null);
        when(studentServiceClient.getStudent(77L)).thenReturn(new StudentSummary(77L, "Lucas Transfer", "2026-0077", "ACTIVE"));
    }

    @Test
    void consolidatesMultiplePeriodsPreservingPolicyVersionsAndMidYearTransferWithoutDuplication() throws Exception {
        GradingPolicy p1 = new GradingPolicy();
        p1.setCode("POL-B1");
        p1.setName("Bimester 1 Points");
        p1.setAcademicPeriodId(101L);
        p1.setPassingScore(new BigDecimal("6.00"));
        p1.setMaxScore(new BigDecimal("10.00"));
        p1.setScaleMode(ScaleMode.POINTS);
        p1.setAverageStrategy(AverageStrategy.ARITHMETIC_AVERAGE);
        p1.setRecoveryStrategy(RecoveryStrategy.REPLACE_IF_HIGHER);
        p1.setRoundingScale(2);
        p1.setRoundingStrategy(RoundingStrategy.HALF_UP);
        p1.setMissingGradeAsZero(false);
        p1.setActive(true);
        p1.setActiveScopeKey(GradingPolicy.buildActiveScopeKey(101L));
        p1.setPolicyVersion(1);
        p1.setUpdatedAt(Instant.now());
        policyRepository.saveAndFlush(p1);

        GradingPolicy p2 = new GradingPolicy();
        p2.setCode("POL-B2");
        p2.setName("Bimester 2 Updated");
        p2.setAcademicPeriodId(102L);
        p2.setPassingScore(new BigDecimal("7.00"));
        p2.setMaxScore(new BigDecimal("10.00"));
        p2.setScaleMode(ScaleMode.POINTS);
        p2.setAverageStrategy(AverageStrategy.ARITHMETIC_AVERAGE);
        p2.setRecoveryStrategy(RecoveryStrategy.REPLACE_IF_HIGHER);
        p2.setRoundingScale(2);
        p2.setRoundingStrategy(RoundingStrategy.HALF_UP);
        p2.setMissingGradeAsZero(false);
        p2.setActive(true);
        p2.setActiveScopeKey(GradingPolicy.buildActiveScopeKey(102L));
        p2.setPolicyVersion(2);
        p2.setUpdatedAt(Instant.now());
        policyRepository.saveAndFlush(p2);

        // Bimester 1 in Classroom 10 (before mid-year transfer)
        gradeRepository.saveAndFlush(buildGrade(77L, 1001L, 10L, 5L, 101L, "8.00", GradeStatus.PUBLISHED));
        // Bimester 2 in Classroom 12 (after mid-year transfer)
        gradeRepository.saveAndFlush(buildGrade(77L, 1002L, 12L, 5L, 102L, "9.00", GradeStatus.PUBLISHED));

        mockMvc.perform(get("/report-cards/student/77/yearly")
                        .param("academicPeriodIds", "101", "102")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(77))
                .andExpect(jsonPath("$.transferDetected").value(true))
                .andExpect(jsonPath("$.distinctClassroomIds", containsInAnyOrder(10, 12)))
                .andExpect(jsonPath("$.subjects", hasSize(1)))
                .andExpect(jsonPath("$.subjects[0].transferDetected").value(true))
                .andExpect(jsonPath("$.subjects[0].annualStatus").value("COMPLETE"))
                .andExpect(jsonPath("$.subjects[0].consolidatedAverage").value(8.5))
                .andExpect(jsonPath("$.subjects[0].periods", hasSize(2)))
                .andExpect(jsonPath("$.subjects[0].periods[0].classroomId").value(10))
                .andExpect(jsonPath("$.subjects[0].periods[0].policy.policyVersion").value(1))
                .andExpect(jsonPath("$.subjects[0].periods[1].classroomId").value(12))
                .andExpect(jsonPath("$.subjects[0].periods[1].policy.policyVersion").value(2));
    }

    @Test
    void returnsPartialStatusWithoutInventingAnnualAverageWhenPeriodsAreMissing() throws Exception {
        gradeRepository.saveAndFlush(buildGrade(77L, 2001L, 10L, 5L, 101L, "8.00", GradeStatus.PUBLISHED));

        mockMvc.perform(get("/report-cards/student/77/yearly")
                        .param("academicPeriodIds", "101", "102", "103", "104")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[0].annualStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.subjects[0].consolidatedAverage").doesNotExist())
                .andExpect(jsonPath("$.subjects[0].periodsWithGrades").value(1))
                .andExpect(jsonPath("$.subjects[0].expectedPeriods").value(4));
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
