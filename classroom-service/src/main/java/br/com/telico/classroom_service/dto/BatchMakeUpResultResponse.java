package br.com.telico.classroom_service.dto;

import java.util.List;

public record BatchMakeUpResultResponse(
        int createdCount,
        int skippedCount,
        boolean countsAsAttendance,
        boolean countsAsLessonJournal,
        List<CalendarEventResponse> createdEvents,
        List<BatchMakeUpPreviewResponse.ConflictItem> skippedConflicts
) {
}
