package br.com.telico.classroom_service.dto;

import java.util.List;

public record CopyLessonJournalResultResponse(
        int createdCount,
        int skippedCount,
        List<LessonJournalResponse> createdEntries,
        List<CopyLessonJournalPreviewResponse.ConflictTarget> skippedConflicts
) {
}
