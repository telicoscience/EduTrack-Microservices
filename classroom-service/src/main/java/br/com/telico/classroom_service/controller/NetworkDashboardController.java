package br.com.telico.classroom_service.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.NetworkDashboardService;
import br.com.telico.classroom_service.service.NetworkDashboardService.DropoutRiskAlert;
import br.com.telico.classroom_service.service.NetworkDashboardService.NetworkOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/reports/network")
@Tag(name = "Education Network Management Dashboard", description = "Multi-school KPIs, rankings, <75% attendance dropout alerts, and LGPD-safe accountability exports (MANAGER only, #148)")
public class NetworkDashboardController {

    private final NetworkDashboardService networkService;

    public NetworkDashboardController(NetworkDashboardService networkService) {
        this.networkService = networkService;
    }

    @GetMapping("/overview")
    @Operation(summary = "Read-only multi-school network indicators and comparative ranking (MANAGER only)")
    public NetworkOverviewResponse getOverview(
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "attendanceRate") String sortBy,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return networkService.buildNetworkOverview(academicPeriodId, sortBy, user);
    }

    @GetMapping("/dropout-alerts")
    @Operation(summary = "Deterministic <75.00% LDB Art. 24 attendance dropout-risk alerts (MANAGER only)")
    public List<DropoutRiskAlert> getDropoutAlerts(
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) String schoolCode,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return networkService.listDropoutRiskAlerts(academicPeriodId, schoolCode, user);
    }

    @GetMapping("/export")
    @Operation(summary = "Export LGPD-safe aggregate multi-school accountability report as CSV or HTML (MANAGER only)")
    public ResponseEntity<byte[]> exportAccountability(
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(defaultValue = "attendanceRate") String sortBy,
            @RequestParam(defaultValue = "csv") String format,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        String normalized = format == null ? "csv" : format.trim().toLowerCase();
        if ("csv".equals(normalized)) {
            String csv = networkService.exportAccountabilityCsv(academicPeriodId, sortBy, user);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-network-accountability.csv").build());
            return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
        }
        if ("html".equals(normalized)) {
            String html = networkService.exportAccountabilityHtml(academicPeriodId, sortBy, user);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "html", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename("edutrack-network-accountability.html").build());
            return ResponseEntity.ok().headers(headers).body(html.getBytes(StandardCharsets.UTF_8));
        }
        throw new BusinessRuleException("Unsupported export format: " + format + " (supported: csv, html)");
    }
}
