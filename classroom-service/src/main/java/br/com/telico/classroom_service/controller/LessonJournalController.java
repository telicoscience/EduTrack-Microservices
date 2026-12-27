package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.CopyLessonJournalPreviewResponse;
import br.com.telico.classroom_service.dto.CopyLessonJournalRequest;
import br.com.telico.classroom_service.dto.CopyLessonJournalResultResponse;
import br.com.telico.classroom_service.dto.LessonJournalRequest;
import br.com.telico.classroom_service.dto.LessonJournalResponse;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.LessonJournalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/lesson-journals")
@Tag(name = "Lesson Journals", description = "Daily lesson journal entries and reviewed multi-class copy (Flow F04)")
public class LessonJournalController {

    private final LessonJournalService journalService;

    public LessonJournalController(LessonJournalService journalService) {
        this.journalService = journalService;
    }

    @GetMapping("/assignments/{assignmentId}")
    @Operation(summary = "List lesson journal entries for a teaching assignment (MANAGER or assigned TEACHER)")
    public List<LessonJournalResponse> listByAssignment(
            @PathVariable Long assignmentId,
            @RequestParam(defaultValue = "false") boolean includeCancelled,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return journalService.listByAssignment(assignmentId, includeCancelled, user);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a lesson journal entry by ID")
    public LessonJournalResponse getById(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return journalService.getById(id, user);
    }

    @PostMapping("/assignments/{assignmentId}")
    @Operation(summary = "Create a lesson journal entry (DRAFT or RECORDED)")
    public ResponseEntity<LessonJournalResponse> create(
            @PathVariable Long assignmentId,
            @Valid @RequestBody LessonJournalRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(journalService.createEntry(assignmentId, request, user));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing lesson journal entry")
    public LessonJournalResponse update(
            @PathVariable Long id,
            @Valid @RequestBody LessonJournalRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return journalService.updateEntry(id, request, user);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft-cancel a lesson journal entry while preserving history")
    public LessonJournalResponse cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return journalService.cancelEntry(id, user);
    }

    @PostMapping("/{sourceId}/copy/preview")
    @Operation(summary = "Preview copying a reviewed lesson entry to chosen dates and assigned classes without writing")
    public CopyLessonJournalPreviewResponse previewCopy(
            @PathVariable Long sourceId,
            @Valid @RequestBody CopyLessonJournalRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return journalService.previewCopy(sourceId, request, user);
    }

    @PostMapping("/{sourceId}/copy")
    @Operation(summary = "Atomically copy a reviewed lesson entry into only the chosen eligible destinations (defaults to DRAFT)")
    public ResponseEntity<CopyLessonJournalResultResponse> applyCopy(
            @PathVariable Long sourceId,
            @Valid @RequestBody CopyLessonJournalRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(journalService.applyCopy(sourceId, request, user));
    }
}
