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

import br.com.telico.classroom_service.dto.ApplyTeachingPlanPreviewResponse;
import br.com.telico.classroom_service.dto.ApplyTeachingPlanRequest;
import br.com.telico.classroom_service.dto.ApplyTeachingPlanResultResponse;
import br.com.telico.classroom_service.dto.TeachingPlanRequest;
import br.com.telico.classroom_service.dto.TeachingPlanResponse;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.TeachingPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/teaching-plans")
@Tag(name = "Teaching Plans", description = "Reusable teaching plans tagged with BNCC skills; applying creates DRAFT journal entries only")
public class TeachingPlanController {

    private final TeachingPlanService planService;

    public TeachingPlanController(TeachingPlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    @Operation(summary = "List visible teaching plans (own plans + school-shared plans for teachers, all for managers)")
    public List<TeachingPlanResponse> list(
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return planService.listPlans(subjectId, query, includeArchived, user);
    }

    @PostMapping
    @Operation(summary = "Create a reusable teaching plan tagged with BNCC skills")
    public ResponseEntity<TeachingPlanResponse> create(
            @Valid @RequestBody TeachingPlanRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.createPlan(request, user));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a reusable teaching plan (owner teacher or manager)")
    public TeachingPlanResponse update(
            @PathVariable Long id,
            @Valid @RequestBody TeachingPlanRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return planService.updatePlan(id, request, user);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Archive a reusable teaching plan (soft-archive)")
    public TeachingPlanResponse archive(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return planService.archivePlan(id, user);
    }

    @PostMapping("/{planId}/apply/preview")
    @Operation(summary = "Preview applying a teaching plan to chosen classes/dates (creates DRAFT journal entries only)")
    public ApplyTeachingPlanPreviewResponse previewApply(
            @PathVariable Long planId,
            @Valid @RequestBody ApplyTeachingPlanRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return planService.previewApply(planId, request, user);
    }

    @PostMapping("/{planId}/apply")
    @Operation(summary = "Apply a reusable teaching plan into chosen classes/dates as DRAFT lesson journal entries")
    public ResponseEntity<ApplyTeachingPlanResultResponse> apply(
            @PathVariable Long planId,
            @Valid @RequestBody ApplyTeachingPlanRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.applyPlanToJournals(planId, request, user));
    }
}
