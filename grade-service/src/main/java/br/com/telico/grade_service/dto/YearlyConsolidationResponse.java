package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.util.List;

import br.com.telico.grade_service.dto.ReportCardResponse.PolicyAppliedSummary;

/**
 * Yearly multi-period academic consolidation read model (Sprint 33 — #115).
 * Preserves each period's original grading policyVersion and tracks mid-year classroom transfers
 * without duplicating records or recalculating closed periods.
 */
public record YearlyConsolidationResponse(
        Long studentId,
        String studentName,
        String studentRegistration,
        boolean publishedOnly,
        List<Long> periodIdsIncluded,
        boolean transferDetected,
        List<Long> distinctClassroomIds,
        String disclaimer,
        List<YearlySubjectConsolidation> subjects
) {
    public record YearlySubjectConsolidation(
            Long subjectId,
            boolean transferDetected,
            List<Long> classroomIds,
            int periodsWithGrades,
            int expectedPeriods,
            BigDecimal consolidatedAverage,
            String annualStatus,
            List<PeriodSnapshot> periods
    ) {
    }

    public record PeriodSnapshot(
            Long academicPeriodId,
            Long classroomId,
            BigDecimal regularAverage,
            BigDecimal recoveryScore,
            BigDecimal finalAverage,
            String publicationStatus,
            String academicResult,
            PolicyAppliedSummary policy
    ) {
    }
}
