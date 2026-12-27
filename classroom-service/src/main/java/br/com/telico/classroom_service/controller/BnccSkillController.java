package br.com.telico.classroom_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.BnccSkillRequest;
import br.com.telico.classroom_service.dto.BnccSkillResponse;
import br.com.telico.classroom_service.service.TeachingPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/bncc-skills")
@Tag(name = "BNCC Skills", description = "Searchable BNCC curriculum skill catalog")
public class BnccSkillController {

    private final TeachingPlanService planService;

    public BnccSkillController(TeachingPlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    @Operation(summary = "Search BNCC curriculum skills by code, keyword, subject code or grade level")
    public List<BnccSkillResponse> search(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String subjectCode,
            @RequestParam(required = false) String gradeLevel
    ) {
        return planService.searchBnccSkills(query, subjectCode, gradeLevel);
    }

    @PostMapping
    @Operation(summary = "Add a BNCC or regional curriculum skill to the catalog (MANAGER only)")
    public ResponseEntity<BnccSkillResponse> create(@Valid @RequestBody BnccSkillRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.createBnccSkill(request));
    }
}
