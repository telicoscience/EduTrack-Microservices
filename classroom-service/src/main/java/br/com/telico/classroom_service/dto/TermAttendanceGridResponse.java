package br.com.telico.classroom_service.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import br.com.telico.classroom_service.model.AttendanceStatus;

public record TermAttendanceGridResponse(
        Long teachingAssignmentId,
        Long classroomId,
        String classroomLabel,
        String schoolCode,
        Long subjectId,
        String subjectLabel,
        Long academicPeriodId,
        String academicPeriodCode,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        BigDecimal minimumAttendancePercentage,
        String denominatorUnit,
        String formulaDescription,
        int totalRecordedSessions,
        int totalRecordedPeriods,
        List<DateColumn> dates,
        List<StudentRow> students
) {
    public record DateColumn(
            Long sessionId,
            LocalDate attendanceDate,
            Integer teachingPeriods,
            String notes,
            int presentCount,
            int absentCount,
            int excusedCount,
            int lateCount
    ) {
    }

    public record CellValue(
            AttendanceStatus status,
            String justification
    ) {
    }

    public record StudentRow(
            Long studentId,
            int totalRecordedPeriods,
            int presentPeriods,
            int absentPeriods,
            int excusedPeriods,
            int latePeriods,
            BigDecimal attendancePercentage,
            boolean belowThreshold,
            String thresholdReason,
            Map<String, CellValue> recordsByDate
    ) {
    }
}
