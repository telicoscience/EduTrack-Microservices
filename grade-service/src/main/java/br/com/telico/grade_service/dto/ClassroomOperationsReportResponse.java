package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Classroom-level operational academic report covering performance, recovery candidates,
 * and missing-grade diagnostics with LGPD minimization (Sprint 33 — #116).
 */
public record ClassroomOperationsReportResponse(
        Long classroomId,
        Long academicPeriodId,
        Instant generatedAt,
        String privacyNotice,
        int totalStudentsEvaluated,
        int recoveryCount,
        int missingGradeStudentCount,
        List<StudentPerformanceRow> performanceRows,
        List<RecoveryEntry> recoveryQueue,
        List<MissingGradeEntry> missingGrades
) {
    public record StudentPerformanceRow(
            Long studentId,
            Long subjectId,
            BigDecimal finalAverage,
            int gradedCount,
            int missingCount,
            String publicationStatus,
            String academicResult
    ) {
    }

    public record RecoveryEntry(
            Long studentId,
            Long subjectId,
            BigDecimal currentAverage,
            BigDecimal passingScore,
            String academicResult
    ) {
    }

    public record MissingGradeEntry(
            Long studentId,
            Long subjectId,
            int missingCount,
            int draftCount
    ) {
    }
}
