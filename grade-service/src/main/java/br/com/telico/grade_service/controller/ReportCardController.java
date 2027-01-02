package br.com.telico.grade_service.controller;

import java.util.List;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.dto.ReportCardResponse;
import br.com.telico.grade_service.dto.YearlyConsolidationResponse;
import br.com.telico.grade_service.service.ReportCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/report-cards")
@Tag(name = "Report Cards", description = "Consolidated student report cards with transparent grading policy details")
public class ReportCardController {

    private final ReportCardService reportCardService;

    public ReportCardController(ReportCardService reportCardService) {
        this.reportCardService = reportCardService;
    }

    @GetMapping("/student/{studentId}")
    @Operation(summary = "Generate student report card", description = "Groups grades by period and subject, applies active GradingPolicy, separates regular from recovery scores, and distinguishes PROVISIONAL vs FINAL.")
    public ReportCardResponse getStudentReportCard(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "false") boolean publishedOnly
    ) {
        return reportCardService.generateReportCard(studentId, academicPeriodId, publishedOnly);
    }

    @GetMapping("/student/{studentId}/yearly")
    @Operation(
            summary = "Generate multi-period yearly academic consolidation",
            description = "Aggregates periods per subject preserving each period's original policyVersion and detecting mid-year classroom transfers without duplicating records (Sprint 33 — #115)."
    )
    public YearlyConsolidationResponse getYearlyConsolidation(
            @PathVariable Long studentId,
            @RequestParam(required = false) List<Long> academicPeriodIds,
            @RequestParam(defaultValue = "false") boolean publishedOnly
    ) {
        return reportCardService.generateYearlyConsolidation(studentId, academicPeriodIds, publishedOnly);
    }
}
