package br.com.telico.student_service.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.student_service.dto.CsvImportRequest;
import br.com.telico.student_service.dto.CsvImportResultResponse;
import br.com.telico.student_service.dto.ImportAuditLogResponse;
import br.com.telico.student_service.security.AuthenticatedUser;
import br.com.telico.student_service.service.StudentCsvImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/students")
@Tag(name = "Student Bulk Operations", description = "Preview-first transactional CSV import, audit history, and LGPD-minimized roster export (MANAGER only, Sprint 33 — #118)")
public class StudentImportController {

    private final StudentCsvImportService importService;

    public StudentImportController(StudentCsvImportService importService) {
        this.importService = importService;
    }

    @PostMapping("/import/preview")
    @Operation(summary = "Dry-run CSV student import preview without writing to the database (MANAGER only)")
    public CsvImportResultResponse previewStudentImport(@Valid @RequestBody CsvImportRequest request) {
        return importService.preview(request);
    }

    @PostMapping("/import/apply")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Apply validated student CSV import transactionally and record immutable audit log (MANAGER only)")
    public CsvImportResultResponse applyStudentImport(
            @Valid @RequestBody CsvImportRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return importService.apply(request, user);
    }

    @GetMapping("/import/audit")
    @Operation(summary = "List immutable CSV import audit history (MANAGER only)")
    public List<ImportAuditLogResponse> listImportAuditLogs() {
        return importService.listAuditLogs();
    }

    @GetMapping("/export")
    @Operation(summary = "Export LGPD-minimized student roster as UTF-8 CSV without CPF (MANAGER only)")
    public ResponseEntity<byte[]> exportMinimizedRosterCsv() {
        String csv = importService.exportMinimizedRosterCsv();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("edutrack-students-roster.csv").build());
        return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
