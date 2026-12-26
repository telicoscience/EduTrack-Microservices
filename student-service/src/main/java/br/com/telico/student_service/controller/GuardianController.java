package br.com.telico.student_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import br.com.telico.student_service.dto.GuardianRequest;
import br.com.telico.student_service.dto.GuardianResponse;
import br.com.telico.student_service.service.GuardianService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/guardians")
@Tag(name = "Guardians", description = "Guardian directory (distinct from authentication accounts)")
public class GuardianController {

    private final GuardianService guardianService;

    public GuardianController(GuardianService guardianService) {
        this.guardianService = guardianService;
    }

    @GetMapping
    @Operation(summary = "List guardians")
    public List<GuardianResponse> findAll(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return guardianService.findAll(activeOnly);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get guardian by ID")
    public GuardianResponse findById(@PathVariable Long id) {
        return guardianService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Register a guardian")
    public ResponseEntity<GuardianResponse> create(@Valid @RequestBody GuardianRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(guardianService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a guardian profile")
    public GuardianResponse update(@PathVariable Long id, @Valid @RequestBody GuardianRequest request) {
        return guardianService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate guardian", description = "Marks guardian inactive while preserving relationship audit history.")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        guardianService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
