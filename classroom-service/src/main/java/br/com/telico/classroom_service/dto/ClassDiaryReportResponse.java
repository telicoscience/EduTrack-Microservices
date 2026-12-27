package br.com.telico.classroom_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.DiaryClosureStatus;

public record ClassDiaryReportResponse(
        Instant generatedAt,
        String generatedByEmail,
        String privacyNotice,
        Long teachingAssignmentId,
        String schoolCode,
        String classroomLabel,
        String subjectLabel,
        String teacherName,
        String academicPeriodCode,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        DiaryClosureStatus diaryStatus,
        Instant submittedAt,
        Instant closedAt,
        BigDecimal minimumAttendancePercentage,
        String denominatorUnit,
        String formulaDescription,
        int totalAttendanceSessions,
        int totalRecordedPeriods,
        int totalRecordedLessons,
        int belowThresholdStudentsCount,
        List<TermAttendanceGridResponse.DateColumn> attendanceDates,
        List<TermAttendanceGridResponse.StudentRow> attendanceStudents,
        List<LessonJournalResponse> lessonJournals,
        List<CalendarEventResponse> calendarEvents
) {
}
