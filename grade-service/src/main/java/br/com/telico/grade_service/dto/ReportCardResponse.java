package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.util.List;

public record ReportCardResponse(
        Long studentId,
        String studentName,
        String studentRegistration,
        Long academicPeriodId,
        boolean publishedOnly,
        BigDecimal overallAverage,
        int totalGradedCount,
        int totalMissingCount,
        int totalZeroCount,
        List<SubjectReportEntry> subjects
) {
    public record SubjectReportEntry(
            Long academicPeriodId,
            Long subjectId,
            Long classroomId,
            BigDecimal regularAverage,
            BigDecimal recoveryScore,
            BigDecimal finalAverage,
            int gradedCount,
            int missingCount,
            int zeroCount,
            int draftCount,
            String publicationStatus,
            String academicResult,
            PolicyAppliedSummary policy,
            List<GradeResponse> grades
    ) {
    }

    public record PolicyAppliedSummary(
            String code,
            String name,
            Integer policyVersion,
            BigDecimal passingScore,
            BigDecimal maxScore,
            String scaleMode,
            String averageStrategy,
            String recoveryStrategy,
            Integer roundingScale,
            String roundingStrategy,
            Boolean missingGradeAsZero
    ) {
    }
}
