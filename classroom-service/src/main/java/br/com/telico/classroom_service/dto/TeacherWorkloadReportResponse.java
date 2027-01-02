package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.util.List;

import br.com.telico.classroom_service.model.DiaryClosureStatus;

/**
 * LGPD-minimized teacher workload and end-of-term closure summary report (Sprint 33 — #116).
 */
public record TeacherWorkloadReportResponse(
        Instant generatedAt,
        String generatedByEmail,
        String privacyNotice,
        Long academicPeriodId,
        String schoolCode,
        int totalTeachers,
        int totalAssignments,
        int totalWeeklyHours,
        int closedDiariesCount,
        int openDiariesCount,
        List<TeacherWorkloadItem> teachers
) {
    public record TeacherWorkloadItem(
            Long teacherId,
            String employeeCode,
            String teacherName,
            int activeAssignments,
            int totalWeeklyHours,
            int totalRecordedPeriods,
            int totalRecordedLessons,
            int closedDiaries,
            int pendingDiaries,
            List<AssignmentClosureSummary> assignments
    ) {}

    public record AssignmentClosureSummary(
            Long assignmentId,
            String classroomLabel,
            String subjectLabel,
            String academicPeriodCode,
            Integer weeklyHours,
            int recordedPeriods,
            int recordedLessons,
            DiaryClosureStatus diaryStatus
    ) {}
}
