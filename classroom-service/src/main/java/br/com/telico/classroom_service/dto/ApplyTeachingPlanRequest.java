package br.com.telico.classroom_service.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public class ApplyTeachingPlanRequest {

    @Valid
    @NotEmpty(message = "Select at least one destination class and date")
    private List<CopyLessonJournalRequest.CopyTarget> targets;

    private boolean skipConflicts = false;

    public List<CopyLessonJournalRequest.CopyTarget> getTargets() {
        return targets;
    }

    public void setTargets(List<CopyLessonJournalRequest.CopyTarget> targets) {
        this.targets = targets;
    }

    public boolean isSkipConflicts() {
        return skipConflicts;
    }

    public void setSkipConflicts(boolean skipConflicts) {
        this.skipConflicts = skipConflicts;
    }
}
