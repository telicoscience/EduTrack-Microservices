package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.TeacherRequest;
import br.com.telico.classroom_service.dto.TeacherResponse;
import br.com.telico.classroom_service.dto.TeachingAssignmentResponse;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;
import br.com.telico.classroom_service.service.TeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/teachers")
@Tag(name = "Teachers", description = "Academic teacher registry (distinct from authentication accounts)")
public class TeacherController {

    private final TeacherService teacherService;
    private final ClassroomAccessPolicy accessPolicy;

    public TeacherController(TeacherService teacherService, ClassroomAccessPolicy accessPolicy) {
        this.teacherService = teacherService;
        this.accessPolicy = accessPolicy;
    }

    @GetMapping("/me/assignments")
    @Operation(summary = "List active teaching assignments for the authenticated teacher")
    public List<TeachingAssignmentResponse> findMyAssignments(@AuthenticationPrincipal AuthenticatedUser user) {
        return accessPolicy.listCurrentTeacherActiveAssignments(user);
    }

    @GetMapping
    @Operation(summary = "List teachers")
    public List<TeacherResponse> findAll(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return teacherService.findAll(activeOnly);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get teacher by ID")
    public TeacherResponse findById(@PathVariable Long id) {
        return teacherService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Register a teacher in the academic domain")
    public ResponseEntity<TeacherResponse> create(@Valid @RequestBody TeacherRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(teacherService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update teacher academic profile")
    public TeacherResponse update(@PathVariable Long id, @Valid @RequestBody TeacherRequest request) {
        return teacherService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate teacher", description = "Marks teacher inactive while preserving teaching assignment history.")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        teacherService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
