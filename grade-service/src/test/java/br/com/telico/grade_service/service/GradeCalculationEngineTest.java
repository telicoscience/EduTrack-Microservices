package br.com.telico.grade_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.telico.grade_service.dto.ReportCardResponse.SubjectReportEntry;
import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.RoundingStrategy;
import br.com.telico.grade_service.model.ScaleMode;

public class GradeCalculationEngineTest {

    private final GradeCalculationEngine engine = new GradeCalculationEngine();

    @Test
    void shouldComputeWeightedAverageWithRoundingMode() {
        GradingPolicy policy = policy("6.00", AverageStrategy.WEIGHTED_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        // (8.0 * 2 + 5.0 * 1) / 3 = 21 / 3 = 7.00; test fractional: (8.0 * 2 + 6.0 * 1) / 3 = 22 / 3 = 7.333... -> 7.33
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "8.00", "2.00", GradeStatus.PUBLISHED),
                grade(2L, "ASSIGNMENT", "6.00", "1.00", GradeStatus.PUBLISHED)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertEquals(new BigDecimal("7.33"), report.regularAverage());
        assertEquals(new BigDecimal("7.33"), report.finalAverage());
        assertEquals("FINAL", report.publicationStatus());
        assertEquals("APPROVED", report.academicResult());
    }

    @Test
    void shouldComputeArithmeticAverageIgnoringWeights() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 1, RoundingStrategy.HALF_UP, false);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "9.00", "5.00", GradeStatus.PUBLISHED),
                grade(2L, "ASSIGNMENT", "5.00", "1.00", GradeStatus.PUBLISHED)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertEquals(new BigDecimal("7.0"), report.regularAverage());
        assertEquals("APPROVED", report.academicResult());
    }

    @Test
    void shouldPreserveZeroSeparatelyFromMissingGradeByDefault() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        // One zero (0.00), one 8.00, one missing (null) -> average of graded is (0 + 8) / 2 = 4.00 (NOT 8/3)
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "0.00", "1.00", GradeStatus.PUBLISHED),
                grade(2L, "ASSIGNMENT", "8.00", "1.00", GradeStatus.PUBLISHED),
                grade(3L, "QUIZ", null, "1.00", GradeStatus.PUBLISHED)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertEquals(new BigDecimal("4.00"), report.regularAverage());
        assertEquals(2, report.gradedCount());
        assertEquals(1, report.missingCount());
        assertEquals(1, report.zeroCount());
        assertEquals("PROVISIONAL", report.publicationStatus());
        assertEquals("RECOVERY_REQUIRED", report.academicResult());
    }

    @Test
    void shouldTreatMissingGradeAsZeroWhenConfiguredByPolicy() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, true);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "9.00", "1.00", GradeStatus.PUBLISHED),
                grade(2L, "QUIZ", null, "1.00", GradeStatus.PUBLISHED)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertEquals(new BigDecimal("4.50"), report.regularAverage());
        assertEquals(1, report.missingCount());
        assertEquals("PROVISIONAL", report.publicationStatus());
    }

    @Test
    void shouldReturnPendingAndNullAverageWhenAllGradesMissing() {
        GradingPolicy policy = policy("6.00", AverageStrategy.WEIGHTED_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", null, "2.00", GradeStatus.DRAFT)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertNull(report.regularAverage());
        assertNull(report.finalAverage());
        assertEquals("PENDING", report.academicResult());
        assertEquals("PROVISIONAL", report.publicationStatus());
        assertEquals(1, report.draftCount());
    }

    @Test
    void shouldApplyReplaceIfHigherRecoveryWithoutLoweringRegularAverage() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        List<Grade> improved = List.of(
                grade(1L, "EXAM", "4.50", "1.00", GradeStatus.PUBLISHED),
                grade(2L, "RECOVERY", "7.00", "1.00", GradeStatus.PUBLISHED)
        );
        SubjectReportEntry improvedReport = engine.calculateSubjectReport(1L, 2L, 3L, improved, policy);
        assertEquals(new BigDecimal("4.50"), improvedReport.regularAverage());
        assertEquals(new BigDecimal("7.00"), improvedReport.recoveryScore());
        assertEquals(new BigDecimal("7.00"), improvedReport.finalAverage());
        assertEquals("APPROVED", improvedReport.academicResult());

        List<Grade> lowerRecovery = List.of(
                grade(1L, "EXAM", "6.50", "1.00", GradeStatus.PUBLISHED),
                grade(2L, "RECOVERY", "4.00", "1.00", GradeStatus.PUBLISHED)
        );
        SubjectReportEntry lowerReport = engine.calculateSubjectReport(1L, 2L, 3L, lowerRecovery, policy);
        assertEquals(new BigDecimal("6.50"), lowerReport.finalAverage());
        assertEquals("APPROVED", lowerReport.academicResult());
    }

    @Test
    void shouldApplyAverageWithRegularRecoveryAndMarkFailedWhenStillBelowPassingScore() {
        GradingPolicy policy = policy("7.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.AVERAGE_WITH_REGULAR, 2, RoundingStrategy.HALF_UP, false);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "4.00", "1.00", GradeStatus.PUBLISHED),
                grade(2L, "RECOVERY", "8.00", "1.00", GradeStatus.PUBLISHED)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        // (4.00 + 8.00) / 2 = 6.00 < passingScore 7.00 -> FAILED
        assertEquals(new BigDecimal("6.00"), report.finalAverage());
        assertEquals("FAILED", report.academicResult());
        assertEquals("FINAL", report.publicationStatus());
    }

    @Test
    void shouldMarkProvisionalWhenAnyGradeIsDraft() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "8.00", "1.00", GradeStatus.DRAFT)
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);
        assertEquals("PROVISIONAL", report.publicationStatus());
        assertEquals(1, report.draftCount());
    }

    @Test
    void shouldExcludeExcusedAssessmentsEvenWhenMissingGradeAsZeroIsEnabled() {
        GradingPolicy policy = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, true);
        Grade excusedGrade = grade(2L, "QUIZ", null, "1.00", GradeStatus.PUBLISHED);
        excusedGrade.setExcused(true);
        List<Grade> grades = List.of(
                grade(1L, "EXAM", "8.00", "1.00", GradeStatus.PUBLISHED),
                excusedGrade
        );

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, grades, policy);

        assertEquals(new BigDecimal("8.00"), report.regularAverage());
        assertEquals(1, report.gradedCount());
        assertEquals(0, report.missingCount());
        assertEquals("FINAL", report.publicationStatus());
        assertEquals("APPROVED", report.academicResult());
    }

    @Test
    void shouldSupportFifteenPointScaleWithoutHardcodedTenPointAssumptions() {
        GradingPolicy policy = policy("9.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        policy.setMaxScore(new BigDecimal("15.00"));
        policy.setScaleMode(ScaleMode.POINTS);

        Grade exam1 = grade(1L, "EXAM", "12.00", "1.00", GradeStatus.PUBLISHED);
        exam1.setActivityMaxScore(new BigDecimal("15.00"));
        Grade exam2 = grade(2L, "ASSIGNMENT", "10.00", "1.00", GradeStatus.PUBLISHED);
        exam2.setActivityMaxScore(new BigDecimal("15.00"));

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, List.of(exam1, exam2), policy);

        assertEquals(new BigDecimal("11.00"), report.finalAverage());
        assertEquals("APPROVED", report.academicResult());
        assertEquals(new BigDecimal("15.00"), report.policy().maxScore());
        assertEquals("POINTS", report.policy().scaleMode());
    }

    @Test
    void shouldNormalizeMixedActivityMaxScoresIntoZeroToHundredPercentageScale() {
        GradingPolicy policy = policy("70.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        policy.setMaxScore(new BigDecimal("100.00"));
        policy.setScaleMode(ScaleMode.PERCENTAGE);

        // 12/15 = 80%, 14/20 = 70% => arithmetic average = 75.00% (>= 70.00% APPROVED)
        Grade exam1 = grade(1L, "EXAM", "12.00", "1.00", GradeStatus.PUBLISHED);
        exam1.setActivityMaxScore(new BigDecimal("15.00"));
        Grade exam2 = grade(2L, "ASSIGNMENT", "14.00", "1.00", GradeStatus.PUBLISHED);
        exam2.setActivityMaxScore(new BigDecimal("20.00"));

        SubjectReportEntry report = engine.calculateSubjectReport(1L, 2L, 3L, List.of(exam1, exam2), policy);

        assertEquals(new BigDecimal("75.00"), report.regularAverage());
        assertEquals(new BigDecimal("75.00"), report.finalAverage());
        assertEquals("APPROVED", report.academicResult());
        assertEquals("PERCENTAGE", report.policy().scaleMode());
        assertEquals(new BigDecimal("100.00"), report.policy().maxScore());
    }

    @Test
    void shouldPreserveHistoricalPolicyVersionCalculationIndependentlyFromNewerPolicies() {
        GradingPolicy historicalV1 = policy("6.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        historicalV1.setCode("POL-2025-CLOSED");
        historicalV1.setPolicyVersion(1);
        historicalV1.setMaxScore(new BigDecimal("10.00"));
        historicalV1.setScaleMode(ScaleMode.POINTS);

        GradingPolicy currentV2 = policy("70.00", AverageStrategy.ARITHMETIC_AVERAGE, RecoveryStrategy.REPLACE_IF_HIGHER, 2, RoundingStrategy.HALF_UP, false);
        currentV2.setCode("POL-2026-PCT");
        currentV2.setPolicyVersion(2);
        currentV2.setMaxScore(new BigDecimal("100.00"));
        currentV2.setScaleMode(ScaleMode.PERCENTAGE);

        List<Grade> grades = List.of(grade(1L, "EXAM", "6.50", "1.00", GradeStatus.PUBLISHED));

        SubjectReportEntry v1Report = engine.calculateSubjectReport(1L, 2L, 3L, grades, historicalV1);
        SubjectReportEntry v2Report = engine.calculateSubjectReport(2L, 2L, 3L, grades, currentV2);

        assertEquals(new BigDecimal("6.50"), v1Report.finalAverage());
        assertEquals("APPROVED", v1Report.academicResult());
        assertEquals(1, v1Report.policy().policyVersion());

        assertEquals(new BigDecimal("65.00"), v2Report.finalAverage());
        assertEquals("RECOVERY_REQUIRED", v2Report.academicResult());
        assertEquals(2, v2Report.policy().policyVersion());
    }

    private GradingPolicy policy(
            String passingScore,
            AverageStrategy avg,
            RecoveryStrategy rec,
            int scale,
            RoundingStrategy rounding,
            boolean missingAsZero
    ) {
        GradingPolicy p = new GradingPolicy();
        p.setCode("TEST-POL");
        p.setName("Test Policy");
        p.setPassingScore(new BigDecimal(passingScore));
        p.setAverageStrategy(avg);
        p.setRecoveryStrategy(rec);
        p.setRoundingScale(scale);
        p.setRoundingStrategy(rounding);
        p.setMissingGradeAsZero(missingAsZero);
        p.setPolicyVersion(1);
        return p;
    }

    private Grade grade(Long activityId, String type, String score, String weight, GradeStatus status) {
        Grade g = new Grade();
        g.setId(activityId);
        g.setStudentId(1L);
        g.setActivityId(activityId);
        g.setClassroomId(3L);
        g.setSubjectId(2L);
        g.setAcademicPeriodId(1L);
        g.setActivityTitle("Act " + activityId);
        g.setActivityType(type);
        g.setActivityMaxScore(new BigDecimal("10.00"));
        g.setActivityWeight(new BigDecimal(weight));
        g.setScore(score != null ? new BigDecimal(score) : null);
        g.setStatus(status);
        return g;
    }
}
