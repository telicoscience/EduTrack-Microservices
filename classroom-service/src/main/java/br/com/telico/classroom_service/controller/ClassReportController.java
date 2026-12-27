package br.com.telico.classroom_service.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.ClassDiaryReportResponse;
import br.com.telico.classroom_service.dto.SupervisionOverviewResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.ClassReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/reports")
@Tag(name = "Accessible Reports", description = "LGPD-minimized attendance and class diary report preview and CSV/HTML export (Flow F08)")
public class ClassReportController {

    private final ClassReportService reportService;

    public ClassReportController(ClassReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/supervision/overview")
    @Operation(summary = "Read-only supervision overview comparing planned, recorded, make-up and unrecorded teaching periods (MANAGER only)")
    public SupervisionOverviewResponse getSupervisionOverview(
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) String schoolCode,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return reportService.buildSupervisionOverview(academicPeriodId, schoolCode, user);
    }

    @GetMapping("/assignments/{assignmentId}/diary")
    @Operation(summary = "Preview structured attendance and class diary report (MANAGER or assigned TEACHER)")
    public ClassDiaryReportResponse previewDiaryReport(
            @PathVariable Long assignmentId,
            @RequestParam(defaultValue = "false") boolean includeDraftJournals,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return reportService.buildDiaryReport(assignmentId, includeDraftJournals, user);
    }

    @GetMapping("/assignments/{assignmentId}/diary/export")
    @Operation(summary = "Export accessible class attendance and diary report as UTF-8 CSV or semantic HTML")
    public ResponseEntity<byte[]> exportDiaryReport(
            @PathVariable Long assignmentId,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(defaultValue = "false") boolean includeDraftJournals,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        String normalized = format == null ? "csv" : format.trim().toLowerCase();
        if ("csv".equals(normalized)) {
            String csv = reportService.exportDiaryCsv(assignmentId, includeDraftJournals, user);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-diary-report-" + assignmentId + ".csv").build());
            return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
        }
        if ("html".equals(normalized)) {
            String html = reportService.exportDiaryAccessibleHtml(assignmentId, includeDraftJournals, user);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "html", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-diary-report-" + assignmentId + ".html").build());
            return ResponseEntity.ok().headers(headers).body(html.getBytes(StandardCharsets.UTF_8));
        }
        throw new BusinessRuleException("Unsupported report export format: " + format + " (supported: csv, html)");
    }
}
