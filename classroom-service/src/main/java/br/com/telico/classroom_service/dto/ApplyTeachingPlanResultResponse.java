package br.com.telico.classroom_service.dto;

import java.util.List;

public record ApplyTeachingPlanResultResponse(
        int createdCount,
        int skippedCount,
        boolean createsDraftOnly,
        boolean recordsTaughtLesson,
        List<LessonJournalResponse> createdDraftEntries,
        List<CopyLessonJournalPreviewResponse.ConflictTarget> skippedConflicts
) {
}
