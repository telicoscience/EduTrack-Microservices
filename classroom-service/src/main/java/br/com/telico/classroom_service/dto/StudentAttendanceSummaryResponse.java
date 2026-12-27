package br.com.telico.classroom_service.dto;

import java.math.BigDecimal;
import java.util.List;

public record StudentAttendanceSummaryResponse(
        Long studentId,
        Long academicPeriodId,
        BigDecimal minimumAttendancePercentage,
        String denominatorUnit,
        String formulaDescription,
        List<SubjectAttendanceItem> subjects
) {
    public record SubjectAttendanceItem(
            Long teachingAssignmentId,
            Long classroomId,
            String classroomLabel,
            Long subjectId,
            String subjectName,
            String subjectCode,
            Long academicPeriodId,
            String academicPeriodCode,
            int totalRecordedPeriods,
            int presentPeriods,
            int absentPeriods,
            int excusedPeriods,
            int latePeriods,
            BigDecimal attendancePercentage,
            boolean belowThreshold,
            String thresholdReason
    ) {
    }
}
