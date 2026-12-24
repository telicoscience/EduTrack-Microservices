package br.com.telico.activity_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.activity_service.dto.ActivityRequest;
import br.com.telico.activity_service.dto.ActivityResponse;
import br.com.telico.activity_service.dto.UpdateActivityStatusRequest;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;
import br.com.telico.activity_service.service.ActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/activities")
@Tag(name = "Activities", description = "Assessment and academic activity registration linked to classroom-service IDs")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    @Operation(summary = "List activities", description = "Filter by classroomId, subjectId, academicPeriodId, teachingAssignmentId, type and/or status.")
    public List<ActivityResponse> findAll(
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) Long teachingAssignmentId,
            @RequestParam(required = false) ActivityType type,
            @RequestParam(required = false) ActivityStatus status
    ) {
        return activityService.findAll(classroomId, subjectId, academicPeriodId, teachingAssignmentId, type, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get activity by ID")
    public ActivityResponse findById(@PathVariable Long id) {
        return activityService.findById(id);
    }

    @GetMapping("/classroom/{classroomId}")
    @Operation(summary = "List activities by classroom")
    public List<ActivityResponse> findByClassroom(
            @PathVariable Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) ActivityType type,
            @RequestParam(required = false) ActivityStatus status
    ) {
        return activityService.findAll(classroomId, subjectId, academicPeriodId, null, type, status);
    }

    @GetMapping("/assignment/{teachingAssignmentId}")
    @Operation(summary = "List activities by teaching assignment")
    public List<ActivityResponse> findByAssignment(
            @PathVariable Long teachingAssignmentId,
            @RequestParam(required = false) ActivityType type,
            @RequestParam(required = false) ActivityStatus status
    ) {
        return activityService.findAll(null, null, null, teachingAssignmentId, type, status);
    }

    @PostMapping
    @Operation(summary = "Register a new activity", description = "Validates classroomId, subjectId, academicPeriodId (and optional teachingAssignmentId) against classroom-service.")
    public ResponseEntity<ActivityResponse> create(@Valid @RequestBody ActivityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an activity")
    public ActivityResponse update(@PathVariable Long id, @Valid @RequestBody ActivityRequest request) {
        return activityService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Transition activity status", description = "Supports DRAFT -> PUBLISHED -> CLOSED and cancellation.")
    public ActivityResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateActivityStatusRequest request
    ) {
        return activityService.updateStatus(id, request.getStatus());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Cancel an activity", description = "Marks the activity CANCELLED while preserving historical records.")
    public ResponseEntity<Void> cancel(@PathVariable Long id) {
        activityService.cancel(id);
        return ResponseEntity.noContent().build();
    }
}
