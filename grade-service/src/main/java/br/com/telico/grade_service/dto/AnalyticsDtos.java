package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record PerformanceBands(
            int abovePassingCount,
            int recoveryRangeCount,
            int belowRecoveryCount,
            BigDecimal passingRatePercent
    ) {
    }

    public record SubjectPerformanceMetric(
            Long subjectId,
            int gradedCount,
            int missingCount,
            int zeroCount,
            BigDecimal meanScore,
            BigDecimal medianScore,
            BigDecimal minScore,
            BigDecimal maxScore,
            BigDecimal passingRatePercent
    ) {
    }

    public record PeriodTrendMetric(
            Long academicPeriodId,
            int gradedCount,
            int missingCount,
            int zeroCount,
            BigDecimal meanScore,
            BigDecimal passingRatePercent,
            BigDecimal deltaFromPreviousPeriod,
            String trendDirection
    ) {
    }

    public record DataQualityReport(
            int totalRecords,
            int gradedCount,
            int missingScoreCount,
            int zeroScoreCount,
            int publishedCount,
            int unpublishedDraftCount,
            BigDecimal completenessRatePercent,
            BigDecimal publicationRatePercent,
            boolean smallSampleWarning,
            String qualityStatus,
            List<String> warnings
    ) {
    }

    public record AnalyticsOverviewResponse(
            String viewerRole,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            boolean publishedOnly,
            BigDecimal passingThreshold,
            BigDecimal recoveryThreshold,
            int totalRecords,
            int gradedCount,
            int missingCount,
            int zeroCount,
            int distinctStudents,
            int distinctClassrooms,
            int distinctSubjects,
            BigDecimal meanScore,
            BigDecimal medianScore,
            BigDecimal minScore,
            BigDecimal maxScore,
            PerformanceBands distribution,
            List<PeriodTrendMetric> periodTrends,
            List<SubjectPerformanceMetric> subjectBreakdown,
            DataQualityReport dataQuality
    ) {
    }

    public record StudentProgressTrendResponse(
            Long studentId,
            Long subjectId,
            boolean publishedOnly,
            BigDecimal passingThreshold,
            BigDecimal overallMeanScore,
            BigDecimal overallMedianScore,
            String overallTrendDirection,
            List<PeriodTrendMetric> periodTrends,
            List<SubjectPerformanceMetric> subjectBreakdown,
            DataQualityReport dataQuality
    ) {
    }
}
