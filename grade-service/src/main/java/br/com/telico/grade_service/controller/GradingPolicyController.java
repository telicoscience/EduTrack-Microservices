package br.com.telico.grade_service.controller;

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

import br.com.telico.grade_service.dto.GradingPolicyRequest;
import br.com.telico.grade_service.dto.GradingPolicyResponse;
import br.com.telico.grade_service.service.GradingPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/grading-policies")
@Tag(name = "Grading Policies", description = "Configurable, versioned average, weight, rounding and recovery policies")
public class GradingPolicyController {

    private final GradingPolicyService policyService;

    public GradingPolicyController(GradingPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    @Operation(summary = "List grading policies")
    public List<GradingPolicyResponse> findAll(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return policyService.findAll(activeOnly);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get grading policy by ID")
    public GradingPolicyResponse findById(@PathVariable Long id) {
        return policyService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Create a grading policy", description = "Configure passing score, average strategy, recovery rule and rounding mode.")
    public ResponseEntity<GradingPolicyResponse> create(@Valid @RequestBody GradingPolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(policyService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a grading policy", description = "Increments policyVersion for transparent recalculation.")
    public GradingPolicyResponse update(@PathVariable Long id, @Valid @RequestBody GradingPolicyRequest request) {
        return policyService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate a grading policy")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        policyService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
