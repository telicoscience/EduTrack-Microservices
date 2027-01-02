package br.com.telico.student_service.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.student_service.model.DataAccessAuditLog;
import br.com.telico.student_service.service.LgpdOffboardingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/students")
@Tag(name = "LGPD Audit & Offboarding", description = "Immutable personal-data audit logs, portability export, and two-step exit anonymization (MANAGER only, #140)")
public class LgpdOffboardingController {

    public record AnonymizeRequest(boolean confirmAnonymization, String reason) {}

    private final LgpdOffboardingService offboardingService;

    public LgpdOffboardingController(LgpdOffboardingService offboardingService) {
        this.offboardingService = offboardingService;
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "List recent personal-data access and mutation audit logs (MANAGER only)")
    public List<DataAccessAuditLog> listAuditLogs() {
        return offboardingService.listRecentAuditLogs();
    }

    @GetMapping("/{id}/lgpd/export")
    @Operation(summary = "Export authorized student portability/offboarding bundle and record audit log (MANAGER only)")
    public Map<String, Object> exportPortabilityBundle(@PathVariable Long id) {
        return offboardingService.exportStudentPortabilityBundle(id);
    }

    @PostMapping("/{id}/lgpd/anonymize")
    @Operation(summary = "Two-step LGPD exit anonymization scrubbing direct PII while preserving statutory IDs (MANAGER only)")
    public Map<String, Object> anonymizeStudent(@PathVariable Long id, @RequestBody AnonymizeRequest request) {
        return offboardingService.anonymizeStudentForExit(
                id,
                request != null && request.confirmAnonymization(),
                request != null ? request.reason() : null
        );
    }
}
