package br.com.telico.classroom_service.controller;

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

import br.com.telico.classroom_service.dto.SubjectRequest;
import br.com.telico.classroom_service.dto.SubjectResponse;
import br.com.telico.classroom_service.service.SubjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/subjects")
@Tag(name = "Subjects", description = "Curricular subject catalog management")
public class SubjectController {

    private final SubjectService subjectService;

    public SubjectController(SubjectService subjectService) {
        this.subjectService = subjectService;
    }

    @GetMapping
    @Operation(summary = "List subjects", description = "Returns all subjects or only active ones when activeOnly=true.")
    public List<SubjectResponse> findAll(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return subjectService.findAll(activeOnly);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get subject by ID")
    public SubjectResponse findById(@PathVariable Long id) {
        return subjectService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Create a subject")
    public ResponseEntity<SubjectResponse> create(@Valid @RequestBody SubjectRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subjectService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a subject")
    public SubjectResponse update(@PathVariable Long id, @Valid @RequestBody SubjectRequest request) {
        return subjectService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate a subject", description = "Marks the subject as inactive while preserving academic history.")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        subjectService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
