package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.util.List;

import br.com.telico.classroom_service.model.DiaryClosureStatus;

public record DiaryClosureStatusResponse(
        Long teachingAssignmentId,
        String assignmentLabel,
        DiaryClosureStatus status,
        boolean readyToSubmit,
        int enrolledStudentsCount,
        int attendanceSessionsCount,
        int attendancePeriodsRecorded,
        int recordedJournalCount,
        int draftJournalCount,
        int belowThresholdStudentsCount,
        int blockerCount,
        int warningCount,
        Instant submittedAt,
        String submittedByEmail,
        Instant closedAt,
        String closedByEmail,
        String closureNotes,
        Instant reopenedAt,
        String reopenedByEmail,
        String reopenReason,
        List<ActionableReminder> reminders
) {
    public record ActionableReminder(
            Long teachingAssignmentId,
            String assignmentLabel,
            String code,
            String severity,
            String title,
            String detail,
            String targetModule,
            String actionLabel
    ) {
    }
}
