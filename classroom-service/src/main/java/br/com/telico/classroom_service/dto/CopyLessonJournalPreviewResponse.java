package br.com.telico.classroom_service.dto;

import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.LessonJournalStatus;

public record CopyLessonJournalPreviewResponse(
        Long sourceEntryId,
        String sourceTopic,
        LessonJournalStatus targetStatus,
        boolean canApply,
        List<EligibleTarget> eligibleTargets,
        List<ConflictTarget> conflicts
) {
    public record EligibleTarget(
            Long teachingAssignmentId,
            String assignmentLabel,
            LocalDate lessonDate
    ) {
    }

    public record ConflictTarget(
            Long teachingAssignmentId,
            String assignmentLabel,
            LocalDate lessonDate,
            String reason
    ) {
    }
}
