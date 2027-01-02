package br.com.telico.classroom_service.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.model.TransportBoardingEvent;
import br.com.telico.classroom_service.model.TransportRoster;
import br.com.telico.classroom_service.service.SchoolTransportService;
import br.com.telico.classroom_service.service.SchoolTransportService.ReconciliationResponse;
import br.com.telico.classroom_service.service.SchoolTransportService.TransportFailureDashboardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/attendance/transport")
@Tag(name = "School Transport Cross-Check", description = "LGPD-minimized bus roster sync, boarding events, and attendance discrepancy reconciliation (#146)")
public class SchoolTransportController {

    public record SyncRosterRequest(Long studentId, String schoolCode, String routeCode, Boolean active) {}

    public record BoardingEventRequest(
            String idempotencyKey,
            Long studentId,
            String schoolCode,
            String routeCode,
            LocalDate serviceDate,
            String eventStatus
    ) {}

    private final SchoolTransportService transportService;

    public SchoolTransportController(SchoolTransportService transportService) {
        this.transportService = transportService;
    }

    @PostMapping("/roster")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Synchronize minimized student school-bus route enrollment (MANAGER/TEACHER)")
    public TransportRoster syncRoster(@RequestBody SyncRosterRequest req) {
        return transportService.syncRoster(
                req.studentId(), req.schoolCode(), req.routeCode(), req.active() == null || req.active()
        );
    }

    @PostMapping("/boardings")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Idempotently ingest bus boarding or route-failure event (MANAGER/TEACHER)")
    public TransportBoardingEvent recordBoarding(@RequestBody BoardingEventRequest req) {
        return transportService.recordBoardingEvent(
                req.idempotencyKey(), req.studentId(), req.schoolCode(), req.routeCode(), req.serviceDate(), req.eventStatus()
        );
    }

    @GetMapping("/reconcile")
    @Operation(summary = "Reconcile bus boardings vs daily classroom attendance with zero non-transport false positives (MANAGER/TEACHER)")
    public ReconciliationResponse reconcile(
            @RequestParam Long assignmentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return transportService.reconcileAssignmentDate(assignmentId, date);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Dashboard of student absences associated with school transport route failures (MANAGER/TEACHER)")
    public TransportFailureDashboardResponse failureDashboard(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String schoolCode
    ) {
        return transportService.failureDashboard(date, schoolCode);
    }
}
