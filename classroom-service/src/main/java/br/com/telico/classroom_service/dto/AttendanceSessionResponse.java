package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.AttendanceStatus;

public record AttendanceSessionResponse(
        Long id,
        Long teachingAssignmentId,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        LocalDate attendanceDate,
        Integer teachingPeriods,
        String notes,
        int presentCount,
        int absentCount,
        int excusedCount,
        int lateCount,
        String recordedByEmail,
        String recordedByRole,
        Instant updatedAt,
        List<EntryItem> entries
) {
    public record EntryItem(
            Long studentId,
            AttendanceStatus status,
            String justification
    ) {
    }
}
