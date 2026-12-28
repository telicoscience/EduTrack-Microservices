package br.com.telico.classroom_service.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.SchoolCalendarEventType;

public record BatchMakeUpPreviewResponse(
        Long academicPeriodId,
        String academicPeriodLabel,
        LocalDate eventDate,
        SchoolCalendarEventType eventType,
        String title,
        Integer teachingPeriods,
        DayOfWeek referenceWeekday,
        LocalDate replacesDate,
        boolean countsAsAttendance,
        boolean countsAsLessonJournal,
        boolean canApply,
        List<TargetItem> eligibleTargets,
        List<ConflictItem> conflicts
) {
    public record TargetItem(
            Long classroomId,
            String schoolCode,
            String classroomLabel,
            String shift,
            Integer schoolYear
    ) {
    }

    public record ConflictItem(
            Long classroomId,
            String classroomLabel,
            String reason
    ) {
    }
}
