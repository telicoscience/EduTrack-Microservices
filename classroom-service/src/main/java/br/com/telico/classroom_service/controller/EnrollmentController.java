package br.com.telico.classroom_service.controller;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.CreateEnrollmentRequest;
import br.com.telico.classroom_service.dto.EnrollmentResponse;
import br.com.telico.classroom_service.dto.TransferEnrollmentRequest;
import br.com.telico.classroom_service.dto.UpdateEnrollmentStatusRequest;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;
import br.com.telico.classroom_service.service.EnrollmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@Tag(name = "Enrollments", description = "Academic enrollment lifecycle and student history across periods")
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final ClassroomAccessPolicy accessPolicy;

    public EnrollmentController(EnrollmentService enrollmentService, ClassroomAccessPolicy accessPolicy) {
        this.enrollmentService = enrollmentService;
        this.accessPolicy = accessPolicy;
    }

    @GetMapping("/enrollments")
    @Operation(summary = "List enrollments", description = "Filter by studentId, classroomId, academicPeriodId and/or status.")
    public List<EnrollmentResponse> findAll(
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) EnrollmentStatus status,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        Long effectiveStudentId = accessPolicy.resolveStudentFilterForEnrollmentList(studentId, user);
        if (user.isGuardian() && effectiveStudentId == null) {
            Set<Long> allowed = accessPolicy.getAllowedGuardianStudentIds(user);
            return enrollmentService.findAll(null, classroomId, academicPeriodId, status)
                    .stream()
                    .filter(e -> allowed.contains(e.studentId()))
                    .toList();
        }
        return enrollmentService.findAll(effectiveStudentId, classroomId, academicPeriodId, status);
    }

    @GetMapping("/enrollments/{id}")
    @Operation(summary = "Get enrollment by ID")
    public EnrollmentResponse findById(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        EnrollmentResponse enrollment = enrollmentService.findById(id);
        accessPolicy.assertCanReadStudentEnrollments(enrollment.studentId(), user);
        return enrollment;
    }

    @GetMapping("/enrollments/student/{studentId}/history")
    @Operation(summary = "Get student enrollment history", description = "Returns all enrollments for a student ordered from most recent period.")
    public List<EnrollmentResponse> findStudentHistory(
            @PathVariable Long studentId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        accessPolicy.assertCanReadStudentEnrollments(studentId, user);
        return enrollmentService.findStudentHistory(studentId);
    }

    @GetMapping("/classrooms/{classroomId}/enrollments")
    @Operation(summary = "List enrollments for a classroom")
    public List<EnrollmentResponse> findByClassroom(
            @PathVariable Long classroomId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) EnrollmentStatus status
    ) {
        return enrollmentService.findClassroomEnrollments(classroomId, academicPeriodId, status);
    }

    @PostMapping("/enrollments")
    @Operation(summary = "Enroll a student in a classroom and academic period", description = "Validates studentId against student-service via REST.")
    public ResponseEntity<EnrollmentResponse> create(@Valid @RequestBody CreateEnrollmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.create(request));
    }

    @PatchMapping("/enrollments/{id}/status")
    @Operation(summary = "Change enrollment status", description = "Transitions an ACTIVE enrollment to TRANSFERRED, COMPLETED or CANCELLED while preserving history.")
    public EnrollmentResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateEnrollmentStatusRequest request
    ) {
        return enrollmentService.updateStatus(id, request);
    }

    @PostMapping("/enrollments/{id}/transfer")
    @Operation(summary = "Transfer an active enrollment to another classroom", description = "Marks the previous enrollment as TRANSFERRED and creates a new ACTIVE enrollment in the target classroom.")
    public ResponseEntity<EnrollmentResponse> transfer(
            @PathVariable Long id,
            @Valid @RequestBody TransferEnrollmentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.transfer(id, request));
    }
}
