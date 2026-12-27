package br.com.telico.classroom_service.dto;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;

import br.com.telico.classroom_service.model.SchoolCalendarEventType;

public record CalendarEventResponse(
        Long id,
        Long academicPeriodId,
        String academicPeriodCode,
        String academicPeriodName,
        Long classroomId,
        String classroomLabel,
        String schoolCode,
        String scope,
        LocalDate eventDate,
        SchoolCalendarEventType eventType,
        String title,
        String description,
        Integer teachingPeriods,
        DayOfWeek referenceWeekday,
        LocalDate replacesDate,
        boolean active,
        boolean countsAsAttendance,
        boolean countsAsLessonJournal,
        Instant createdAt,
        Instant updatedAt
) {
}
