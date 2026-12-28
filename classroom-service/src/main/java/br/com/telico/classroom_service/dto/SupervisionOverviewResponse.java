package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.util.List;

import br.com.telico.classroom_service.model.DiaryClosureStatus;

public record SupervisionOverviewResponse(
        Instant refreshedAt,
        String requestedByEmail,
        boolean readOnly,
        int totalAssignments,
        int assignmentsNeedingAttention,
        List<AssignmentSupervisionItem> items
) {
    public record AssignmentSupervisionItem(
            Long assignmentId,
            Long classroomId,
            String schoolCode,
            String classroomLabel,
            String subjectLabel,
            String teacherName,
            Long academicPeriodId,
            String academicPeriodCode,
            int plannedPeriods,
            int recordedPeriods,
            int makeupPeriods,
            int unrecordedPeriods,
            int recordedJournals,
            int studentsBelowThreshold,
            DiaryClosureStatus diaryStatus,
            Instant lastAttendanceAt,
            String lastRecordedByEmail,
            List<String> attentionReasons
    ) {
    }
}
