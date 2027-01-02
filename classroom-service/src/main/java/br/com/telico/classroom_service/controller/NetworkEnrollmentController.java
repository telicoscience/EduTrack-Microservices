package br.com.telico.classroom_service.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.NetworkEnrollmentService;
import br.com.telico.classroom_service.service.NetworkEnrollmentService.BatchReenrollResponse;
import br.com.telico.classroom_service.service.NetworkEnrollmentService.NetworkTransferResponse;
import br.com.telico.classroom_service.service.NetworkEnrollmentService.PreEnrollmentResponse;
import br.com.telico.classroom_service.service.NetworkEnrollmentService.SeatAvailabilityResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/enrollments")
@Tag(name = "Network Enrollments & Waitlist", description = "Pre-enrollment waitlist, seat availability, batch re-enrollment, and inter-school network transfers (#142)")
public class NetworkEnrollmentController {

    public record SubmitPreEnrollmentRequest(
            Long studentId,
            String applicantName,
            String preferredSchoolCode,
            String secondarySchoolCode,
            String desiredGrade,
            Long academicPeriodId
    ) {}

    public record AllocateSeatRequest(Long targetClassroomId) {}

    public record BatchReenrollRequest(
            Long sourceClassroomId,
            Long sourcePeriodId,
            Long targetClassroomId,
            Long targetPeriodId
    ) {}

    public record NetworkTransferRequest(Long targetClassroomId) {}

    private final NetworkEnrollmentService networkEnrollmentService;

    public NetworkEnrollmentController(NetworkEnrollmentService networkEnrollmentService) {
        this.networkEnrollmentService = networkEnrollmentService;
    }

    @PostMapping("/pre-enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit online pre-enrollment request and receive waitlist protocol & position")
    public PreEnrollmentResponse submitPreEnrollment(
            @RequestBody SubmitPreEnrollmentRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return networkEnrollmentService.submitPreEnrollment(
                request.studentId(),
                request.applicantName(),
                request.preferredSchoolCode(),
                request.secondarySchoolCode(),
                request.desiredGrade(),
                request.academicPeriodId(),
                user
        );
    }

    @GetMapping("/pre-enrollments/{protocolCode}")
    @Operation(summary = "Track pre-enrollment status and live waitlist position by protocol code")
    public PreEnrollmentResponse trackPreEnrollment(@PathVariable String protocolCode) {
        return networkEnrollmentService.getByProtocol(protocolCode);
    }

    @PostMapping("/pre-enrollments/{id}/allocate")
    @Operation(summary = "Allocate waitlisted pre-enrollment atomically into a classroom seat (MANAGER only)")
    public PreEnrollmentResponse allocateSeat(@PathVariable Long id, @RequestBody AllocateSeatRequest request) {
        return networkEnrollmentService.allocateSeat(id, request.targetClassroomId());
    }

    @GetMapping("/seats")
    @Operation(summary = "Check available seats per school and classroom")
    public SeatAvailabilityResponse getSeats(
            @RequestParam(required = false) String schoolCode,
            @RequestParam(required = false) Long academicPeriodId
    ) {
        return networkEnrollmentService.getSeatAvailability(schoolCode, academicPeriodId);
    }

    @PostMapping("/batch-reenroll/preview")
    @Operation(summary = "Dry-run preview of batch re-enrollment into next academic period (MANAGER only)")
    public BatchReenrollResponse previewBatchReenroll(@RequestBody BatchReenrollRequest request) {
        return networkEnrollmentService.batchReenroll(
                request.sourceClassroomId(), request.sourcePeriodId(),
                request.targetClassroomId(), request.targetPeriodId(), true
        );
    }

    @PostMapping("/batch-reenroll/apply")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Apply batch re-enrollment atomically respecting classroom seat capacity (MANAGER only)")
    public BatchReenrollResponse applyBatchReenroll(@RequestBody BatchReenrollRequest request) {
        return networkEnrollmentService.batchReenroll(
                request.sourceClassroomId(), request.sourcePeriodId(),
                request.targetClassroomId(), request.targetPeriodId(), false
        );
    }

    @PostMapping("/{id}/network-transfer")
    @Operation(summary = "Transfer student between schools in the education network preserving history (MANAGER only)")
    public NetworkTransferResponse networkTransfer(@PathVariable Long id, @RequestBody NetworkTransferRequest request) {
        return networkEnrollmentService.networkTransfer(id, request.targetClassroomId());
    }
}
