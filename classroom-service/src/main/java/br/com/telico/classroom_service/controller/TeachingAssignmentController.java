package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.TeachingAssignmentRequest;
import br.com.telico.classroom_service.dto.TeachingAssignmentResponse;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.service.TeachingAssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/teaching-assignments")
@Tag(name = "Teaching Assignments", description = "Links teachers to classrooms, subjects and academic periods")
public class TeachingAssignmentController {

    private final TeachingAssignmentService assignmentService;

    public TeachingAssignmentController(TeachingAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @GetMapping
    @Operation(summary = "List teaching assignments", description = "Filter by teacherId, classroomId, subjectId, academicPeriodId and/or status.")
    public List<TeachingAssignmentResponse> findAll(
            @RequestParam(required = false) Long teacherId,
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) TeachingAssignmentStatus status
    ) {
        return assignmentService.findAll(teacherId, classroomId, subjectId, academicPeriodId, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get teaching assignment by ID")
    public TeachingAssignmentResponse findById(@PathVariable Long id) {
        return assignmentService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Assign a teacher to a classroom, subject and academic period")
    public ResponseEntity<TeachingAssignmentResponse> create(@Valid @RequestBody TeachingAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentService.create(request));
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate teaching assignment", description = "Marks the assignment inactive while preserving academic history.")
    public TeachingAssignmentResponse deactivate(@PathVariable Long id) {
        return assignmentService.deactivate(id);
    }
}
