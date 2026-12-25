package br.com.telico.grade_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.telico.grade_service.dto.AnalyticsDtos.AnalyticsOverviewResponse;
import br.com.telico.grade_service.dto.AnalyticsDtos.DataQualityReport;
import br.com.telico.grade_service.dto.AnalyticsDtos.StudentProgressTrendResponse;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;

class LearningAnalyticsEngineTest {

    private final LearningAnalyticsEngine engine = new LearningAnalyticsEngine();

    @Test
    void shouldComputeDescriptiveIndicatorsAndKeepMissingDistinctFromZero() {
        GradingPolicy policy = defaultPolicy(); // passing 6.00, recovery 4.00, scale 2
        List<Grade> grades = List.of(
                grade(1L, 10L, 1L, 100L, 1L, new BigDecimal("0.00"), GradeStatus.PUBLISHED),
                grade(2L, 11L, 1L, 100L, 1L, new BigDecimal("5.00"), GradeStatus.PUBLISHED),
                grade(3L, 12L, 1L, 100L, 1L, new BigDecimal("7.00"), GradeStatus.PUBLISHED),
                grade(4L, 13L, 1L, 100L, 1L, new BigDecimal("8.00"), GradeStatus.PUBLISHED),
                grade(5L, 14L, 1L, 100L, 1L, new BigDecimal("10.00"), GradeStatus.PUBLISHED),
                grade(6L, 15L, 1L, 100L, 1L, null, GradeStatus.DRAFT)
        );

        AnalyticsOverviewResponse overview = engine.buildOverview("MANAGER", 1L, 100L, 1L, false, grades, policy);

        assertEquals(6, overview.totalRecords());
        assertEquals(5, overview.gradedCount());
        assertEquals(1, overview.missingCount());
        assertEquals(1, overview.zeroCount());
        assertEquals(new BigDecimal("6.00"), overview.meanScore());
        assertEquals(new BigDecimal("7.00"), overview.medianScore());
        assertEquals(new BigDecimal("0.00"), overview.minScore());
        assertEquals(new BigDecimal("10.00"), overview.maxScore());

        // Passing >= 6.00 (7, 8, 10 -> 3), Recovery [4, 6) (5 -> 1), Below 4 (0 -> 1)
        assertEquals(3, overview.distribution().abovePassingCount());
        assertEquals(1, overview.distribution().recoveryRangeCount());
        assertEquals(1, overview.distribution().belowRecoveryCount());
        assertEquals(new BigDecimal("60.0"), overview.distribution().passingRatePercent());

        // Data quality flags missing + draft + explicit zero, but sample >= 5
        assertFalse(overview.dataQuality().smallSampleWarning());
        assertEquals("NEEDS_ATTENTION", overview.dataQuality().qualityStatus());
        assertEquals(new BigDecimal("83.3"), overview.dataQuality().completenessRatePercent());
        assertEquals(new BigDecimal("83.3"), overview.dataQuality().publicationRatePercent());
        assertTrue(overview.dataQuality().warnings().stream().anyMatch(w -> w.contains("missing scores")));
        assertTrue(overview.dataQuality().warnings().stream().anyMatch(w -> w.contains("0.00")));
    }

    @Test
    void shouldComputeEvenMedianAndMultiPeriodProgressTrends() {
        GradingPolicy policy = defaultPolicy();
        List<Grade> grades = List.of(
                grade(1L, 10L, 1L, 100L, 1L, new BigDecimal("6.00"), GradeStatus.PUBLISHED),
                grade(2L, 10L, 1L, 101L, 1L, new BigDecimal("7.00"), GradeStatus.PUBLISHED),
                grade(3L, 10L, 1L, 100L, 2L, new BigDecimal("8.00"), GradeStatus.PUBLISHED),
                grade(4L, 10L, 1L, 101L, 2L, new BigDecimal("9.00"), GradeStatus.PUBLISHED)
        );

        StudentProgressTrendResponse trends = engine.buildStudentTrends(10L, null, true, grades, policy);

        assertEquals(new BigDecimal("7.50"), trends.overallMeanScore());
        assertEquals(new BigDecimal("7.50"), trends.overallMedianScore());
        assertEquals("IMPROVING", trends.overallTrendDirection());
        assertEquals(2, trends.periodTrends().size());
        assertEquals("BASELINE", trends.periodTrends().get(0).trendDirection());
        assertNull(trends.periodTrends().get(0).deltaFromPreviousPeriod());
        assertEquals(new BigDecimal("2.00"), trends.periodTrends().get(1).deltaFromPreviousPeriod());
        assertEquals("IMPROVING", trends.periodTrends().get(1).trendDirection());
        assertEquals(2, trends.subjectBreakdown().size());
    }

    @Test
    void shouldClassifyGoodAndInsufficientDataQualityCorrectly() {
        DataQualityReport empty = engine.buildDataQualityReport(List.of());
        assertEquals("INSUFFICIENT_DATA", empty.qualityStatus());
        assertTrue(empty.smallSampleWarning());

        List<Grade> cleanGrades = List.of(
                grade(1L, 10L, 1L, 100L, 1L, new BigDecimal("7.00"), GradeStatus.PUBLISHED),
                grade(2L, 11L, 1L, 100L, 1L, new BigDecimal("7.50"), GradeStatus.PUBLISHED),
                grade(3L, 12L, 1L, 100L, 1L, new BigDecimal("8.00"), GradeStatus.PUBLISHED),
                grade(4L, 13L, 1L, 100L, 1L, new BigDecimal("8.50"), GradeStatus.PUBLISHED),
                grade(5L, 14L, 1L, 100L, 1L, new BigDecimal("9.00"), GradeStatus.PUBLISHED)
        );
        DataQualityReport good = engine.buildDataQualityReport(cleanGrades);
        assertEquals("GOOD", good.qualityStatus());
        assertFalse(good.smallSampleWarning());
        assertEquals(new BigDecimal("100.0"), good.completenessRatePercent());
        assertEquals(new BigDecimal("100.0"), good.publicationRatePercent());
        assertTrue(good.warnings().isEmpty());
    }

    private GradingPolicy defaultPolicy() {
        GradingPolicy policy = new GradingPolicy();
        policy.setPassingScore(new BigDecimal("6.00"));
        policy.setRoundingScale(2);
        return policy;
    }

    private Grade grade(
            Long id,
            Long studentId,
            Long classroomId,
            Long subjectId,
            Long periodId,
            BigDecimal score,
            GradeStatus status
    ) {
        Grade g = new Grade();
        g.setId(id);
        g.setStudentId(studentId);
        g.setActivityId(1000L + id);
        g.setClassroomId(classroomId);
        g.setSubjectId(subjectId);
        g.setAcademicPeriodId(periodId);
        g.setActivityTitle("Activity " + id);
        g.setActivityType("EXAM");
        g.setActivityMaxScore(new BigDecimal("10.00"));
        g.setActivityWeight(BigDecimal.ONE);
        g.setScore(score);
        g.setStatus(status);
        return g;
    }
}
