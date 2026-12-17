package br.com.telico.student_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.student_service.dto.CreateGuardianRelationshipRequest;
import br.com.telico.student_service.dto.GuardianRelationshipResponse;
import br.com.telico.student_service.dto.RevokeGuardianRelationshipRequest;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.service.GuardianRelationshipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@Tag(name = "Guardian-Student Relationships", description = "N:M guardian-student links and revocation audit history (authorization enforced in Sprint 9)")
public class GuardianRelationshipController {

    private final GuardianRelationshipService relationshipService;

    public GuardianRelationshipController(GuardianRelationshipService relationshipService) {
        this.relationshipService = relationshipService;
    }

    @GetMapping("/guardian-relationships")
    @Operation(summary = "List guardian-student relationships")
    public List<GuardianRelationshipResponse> findAll(
            @RequestParam(required = false) Long guardianId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) RelationshipStatus status
    ) {
        return relationshipService.findAll(guardianId, studentId, status);
    }

    @GetMapping("/guardian-relationships/{id}")
    @Operation(summary = "Get guardian-student relationship by ID")
    public GuardianRelationshipResponse findById(@PathVariable Long id) {
        return relationshipService.findById(id);
    }

    @GetMapping("/students/{studentId}/guardians")
    @Operation(summary = "List guardians linked to a student")
    public List<GuardianRelationshipResponse> findGuardiansForStudent(
            @PathVariable Long studentId,
            @RequestParam(defaultValue = "false") boolean activeOnly
    ) {
        return relationshipService.findGuardiansForStudent(studentId, activeOnly);
    }

    @GetMapping("/guardians/{guardianId}/students")
    @Operation(summary = "List students linked to a guardian")
    public List<GuardianRelationshipResponse> findStudentsForGuardian(
            @PathVariable Long guardianId,
            @RequestParam(defaultValue = "false") boolean activeOnly
    ) {
        return relationshipService.findStudentsForGuardian(guardianId, activeOnly);
    }

    @PostMapping("/guardian-relationships")
    @Operation(summary = "Associate a guardian with a student")
    public ResponseEntity<GuardianRelationshipResponse> create(
            @Valid @RequestBody CreateGuardianRelationshipRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(relationshipService.create(request));
    }

    @PatchMapping("/guardian-relationships/{id}/revoke")
    @Operation(summary = "Revoke a guardian-student relationship", description = "Marks the relationship REVOKED with timestamp and reason while preserving audit history.")
    public GuardianRelationshipResponse revoke(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) RevokeGuardianRelationshipRequest request
    ) {
        return relationshipService.revoke(id, request);
    }
}
