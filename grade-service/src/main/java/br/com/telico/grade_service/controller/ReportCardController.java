package br.com.telico.grade_service.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse;
import br.com.telico.grade_service.dto.ReportCardResponse;
import br.com.telico.grade_service.dto.YearlyConsolidationResponse;
import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.service.GradeReportExportService;
import br.com.telico.grade_service.service.ReportCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/report-cards")
@Tag(name = "Report Cards", description = "Consolidated student report cards with transparent grading policy details")
public class ReportCardController {

    private final ReportCardService reportCardService;
    private final GradeReportExportService reportExportService;

    public ReportCardController(ReportCardService reportCardService) {
        this(reportCardService, null);
    }

    @Autowired
    public ReportCardController(
            ReportCardService reportCardService,
            GradeReportExportService reportExportService
    ) {
        this.reportCardService = reportCardService;
        this.reportExportService = reportExportService;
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

    @GetMapping("/student/{studentId}/export")
    @Operation(
            summary = "Export LGPD-minimized student report card as CSV, accessible HTML or versioned PDF",
            description = "Enforces RBAC and published-only visibility for students and guardians; neutralizes spreadsheet formula injection and generates accessible PDF 1.4 with template versioning (Sprint 33 — #116, #117)."
    )
    public ResponseEntity<byte[]> exportStudentReportCard(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "false") boolean publishedOnly,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String schoolName,
            @RequestParam(defaultValue = "pt-BR") String lang
    ) {
        String normalized = format == null ? "csv" : format.trim().toLowerCase();
        if ("csv".equals(normalized)) {
            String csv = reportExportService.exportStudentReportCardCsv(studentId, academicPeriodId, publishedOnly);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-report-card-" + studentId + ".csv").build());
            return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
        }
        if ("html".equals(normalized)) {
            String html = reportExportService.exportStudentReportCardHtml(studentId, academicPeriodId, publishedOnly);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "html", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-report-card-" + studentId + ".html").build());
            return ResponseEntity.ok().headers(headers).body(html.getBytes(StandardCharsets.UTF_8));
        }
        if ("pdf".equals(normalized)) {
            byte[] pdf = reportExportService.exportStudentReportCardPdf(studentId, academicPeriodId, publishedOnly, schoolName, lang);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-report-card-" + studentId + ".pdf").build());
            return ResponseEntity.ok().headers(headers).body(pdf);
        }
        throw new BusinessRuleException("Unsupported report export format: " + format + " (supported: csv, html, pdf)");
    }

    @GetMapping("/classroom/{classroomId}/operations")
    @Operation(
            summary = "Classroom academic performance, recovery queue and missing-grade operational report (MANAGER/TEACHER)",
            description = "Returns LGPD-minimized classroom performance, recovery list, and missing/draft grades summary (Sprint 33 — #116)."
    )
    public ClassroomOperationsReportResponse getClassroomOperationsReport(
            @PathVariable Long classroomId,
            @RequestParam(required = false) Long academicPeriodId
    ) {
        return reportExportService.buildClassroomOperationsReport(classroomId, academicPeriodId);
    }

    @GetMapping("/classroom/{classroomId}/operations/export")
    @Operation(
            summary = "Export classroom operational report as UTF-8 CSV or accessible HTML (MANAGER/TEACHER)",
            description = "Exports classroom performance, recovery and missing-grade rows with CSV formula-injection neutralization (Sprint 33 — #116)."
    )
    public ResponseEntity<byte[]> exportClassroomOperationsReport(
            @PathVariable Long classroomId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "csv") String format
    ) {
        String normalized = format == null ? "csv" : format.trim().toLowerCase();
        if ("csv".equals(normalized)) {
            String csv = reportExportService.exportClassroomOperationsCsv(classroomId, academicPeriodId);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-classroom-report-" + classroomId + ".csv").build());
            return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
        }
        if ("html".equals(normalized)) {
            String html = reportExportService.exportClassroomOperationsHtml(classroomId, academicPeriodId);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "html", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-classroom-report-" + classroomId + ".html").build());
            return ResponseEntity.ok().headers(headers).body(html.getBytes(StandardCharsets.UTF_8));
        }
        throw new BusinessRuleException("Unsupported report export format: " + format + " (supported: csv, html)");
    }
}
