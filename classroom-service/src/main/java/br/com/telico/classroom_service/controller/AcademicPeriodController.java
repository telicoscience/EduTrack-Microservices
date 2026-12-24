package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.AcademicPeriodRequest;
import br.com.telico.classroom_service.dto.AcademicPeriodResponse;
import br.com.telico.classroom_service.dto.UpdateAcademicPeriodStatusRequest;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.service.AcademicPeriodService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/academic-periods")
@Tag(name = "Academic Periods", description = "Academic year and term lifecycle management")
public class AcademicPeriodController {

    private final AcademicPeriodService academicPeriodService;

    public AcademicPeriodController(AcademicPeriodService academicPeriodService) {
        this.academicPeriodService = academicPeriodService;
    }

    @GetMapping
    @Operation(summary = "List academic periods", description = "Optionally filter by schoolYear and/or status.")
    public List<AcademicPeriodResponse> findAll(
            @RequestParam(required = false) Integer schoolYear,
            @RequestParam(required = false) AcademicPeriodStatus status
    ) {
        return academicPeriodService.findAll(schoolYear, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get academic period by ID")
    public AcademicPeriodResponse findById(@PathVariable Long id) {
        return academicPeriodService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Create an academic period")
    public ResponseEntity<AcademicPeriodResponse> create(@Valid @RequestBody AcademicPeriodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(academicPeriodService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an academic period")
    public AcademicPeriodResponse update(@PathVariable Long id, @Valid @RequestBody AcademicPeriodRequest request) {
        return academicPeriodService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update academic period status")
    public AcademicPeriodResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateAcademicPeriodStatusRequest request
    ) {
        return academicPeriodService.updateStatus(id, request.getStatus());
    }
}
