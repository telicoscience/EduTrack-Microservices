package br.com.telico.classroom_service.dto;

import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.LessonJournalStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public class CopyLessonJournalRequest {

    @Valid
    @NotEmpty(message = "Select at least one destination class and date")
    private List<CopyTarget> targets;

    private LessonJournalStatus targetStatus = LessonJournalStatus.DRAFT;

    private boolean skipConflicts = false;

    public static class CopyTarget {
        @NotNull(message = "teachingAssignmentId is required")
        private Long teachingAssignmentId;

        @NotNull(message = "lessonDate is required")
        private LocalDate lessonDate;

        public Long getTeachingAssignmentId() {
            return teachingAssignmentId;
        }

        public void setTeachingAssignmentId(Long teachingAssignmentId) {
            this.teachingAssignmentId = teachingAssignmentId;
        }

        public LocalDate getLessonDate() {
            return lessonDate;
        }

        public void setLessonDate(LocalDate lessonDate) {
            this.lessonDate = lessonDate;
        }
    }

    public List<CopyTarget> getTargets() {
        return targets;
    }

    public void setTargets(List<CopyTarget> targets) {
        this.targets = targets;
    }

    public LessonJournalStatus getTargetStatus() {
        return targetStatus;
    }

    public void setTargetStatus(LessonJournalStatus targetStatus) {
        this.targetStatus = targetStatus;
    }

    public boolean isSkipConflicts() {
        return skipConflicts;
    }

    public void setSkipConflicts(boolean skipConflicts) {
        this.skipConflicts = skipConflicts;
    }
}
