package br.com.telico.classroom_service.dto;

import java.util.List;

public record ApplyTeachingPlanPreviewResponse(
        Long planId,
        String planTitle,
        boolean createsDraftOnly,
        boolean recordsTaughtLesson,
        boolean canApply,
        List<CopyLessonJournalPreviewResponse.EligibleTarget> eligibleTargets,
        List<CopyLessonJournalPreviewResponse.ConflictTarget> conflicts
) {
}
