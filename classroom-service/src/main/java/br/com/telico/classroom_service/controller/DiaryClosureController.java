package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.DiaryClosureActionRequest;
import br.com.telico.classroom_service.dto.DiaryClosureStatusResponse;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.DiaryClosureService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/diary-closures")
@Tag(name = "Class Diary Closure", description = "Term diary closure workflow (OPEN -> SUBMITTED -> CLOSED), reopen with reason, and actionable reminders (CW05 / R07)")
public class DiaryClosureController {

    private final DiaryClosureService closureService;

    public DiaryClosureController(DiaryClosureService closureService) {
        this.closureService = closureService;
    }

    @GetMapping("/assignments/{assignmentId}")
    @Operation(summary = "Evaluate class diary closure readiness, status and actionable reminders")
    public DiaryClosureStatusResponse getStatus(
            @PathVariable Long assignmentId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return closureService.evaluateAssignmentClosure(assignmentId, user);
    }

    @GetMapping("/reminders/me")
    @Operation(summary = "List aggregated actionable reminders across active teaching assignments")
    public List<DiaryClosureStatusResponse.ActionableReminder> listMyReminders(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return closureService.listMyActionableReminders(user);
    }

    @PostMapping("/assignments/{assignmentId}/submit")
    @Operation(summary = "Submit a ready class diary for final manager closure (requires zero blockers)")
    public DiaryClosureStatusResponse submit(
            @PathVariable Long assignmentId,
            @Valid @RequestBody(required = false) DiaryClosureActionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return closureService.submitForClosure(assignmentId, request != null ? request.getNotes() : null, user);
    }

    @PostMapping("/assignments/{assignmentId}/close")
    @Operation(summary = "Finalize and lock a class diary (MANAGER only)")
    public DiaryClosureStatusResponse close(
            @PathVariable Long assignmentId,
            @Valid @RequestBody(required = false) DiaryClosureActionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return closureService.closeDiary(assignmentId, request != null ? request.getNotes() : null, user);
    }

    @PostMapping("/assignments/{assignmentId}/reopen")
    @Operation(summary = "Reopen a submitted or closed class diary with mandatory audit reason (MANAGER only)")
    public DiaryClosureStatusResponse reopen(
            @PathVariable Long assignmentId,
            @Valid @RequestBody DiaryClosureActionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return closureService.reopenDiary(assignmentId, request.getNotes(), user);
    }
}
