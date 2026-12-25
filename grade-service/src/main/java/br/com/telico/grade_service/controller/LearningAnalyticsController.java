package br.com.telico.grade_service.controller;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.dto.AnalyticsDtos.AnalyticsOverviewResponse;
import br.com.telico.grade_service.dto.AnalyticsDtos.DataQualityReport;
import br.com.telico.grade_service.dto.AnalyticsDtos.StudentProgressTrendResponse;
import br.com.telico.grade_service.service.LearningAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/analytics")
@Tag(name = "Learning Analytics", description = "Descriptive performance indicators, progress trends and data quality checks")
public class LearningAnalyticsController {

    private final LearningAnalyticsService analyticsService;

    public LearningAnalyticsController(LearningAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    @Operation(
            summary = "Get descriptive performance overview and trends",
            description = "Restricted to MANAGER (full scope) and TEACHER (active teaching assignments). Excludes null missing entries from averages."
    )
    public AnalyticsOverviewResponse getOverview(
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "false") boolean publishedOnly
    ) {
        return analyticsService.getOverview(classroomId, subjectId, academicPeriodId, publishedOnly);
    }

    @GetMapping("/data-quality")
    @Operation(
            summary = "Run data quality checks on grade records",
            description = "Reports completeness, publication rate, missing (null) entries, explicit zeros and small-sample warnings."
    )
    public DataQualityReport getDataQuality(
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId
    ) {
        return analyticsService.getDataQuality(classroomId, subjectId, academicPeriodId);
    }

    @GetMapping("/students/{studentId}/trends")
    @Operation(
            summary = "Get student progress trends across academic periods",
            description = "Students and active guardians receive published-only trends for their authorized studentId(s); teachers are scoped to assigned classes."
    )
    public StudentProgressTrendResponse getStudentTrends(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(defaultValue = "false") boolean publishedOnly
    ) {
        return analyticsService.getStudentTrends(studentId, subjectId, publishedOnly);
    }
}
