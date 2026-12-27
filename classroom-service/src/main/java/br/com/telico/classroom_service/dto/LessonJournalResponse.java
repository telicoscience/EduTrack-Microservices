package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.time.LocalDate;

import br.com.telico.classroom_service.model.LessonJournalStatus;

public record LessonJournalResponse(
        Long id,
        Long teachingAssignmentId,
        Long classroomId,
        String classroomLabel,
        Long subjectId,
        String subjectLabel,
        Long academicPeriodId,
        String academicPeriodCode,
        LocalDate lessonDate,
        Integer teachingPeriods,
        String topic,
        String contentSummary,
        String methodology,
        String homework,
        String bnccCodes,
        LessonJournalStatus status,
        Long copiedFromEntryId,
        String recordedByEmail,
        String recordedByRole,
        Instant createdAt,
        Instant updatedAt
) {
}
