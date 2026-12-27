package br.com.telico.classroom_service.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.AttendanceSessionResponse;
import br.com.telico.classroom_service.dto.BulkDayAttendanceRequest;
import br.com.telico.classroom_service.dto.DailyAttendanceRequest;
import br.com.telico.classroom_service.dto.StudentAttendanceSummaryResponse;
import br.com.telico.classroom_service.dto.TermAttendanceGridResponse;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/attendance")
@Tag(name = "Attendance", description = "Daily attendance roll call, single-day bulk marking, term grid and student summary")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PutMapping("/assignments/{assignmentId}/daily")
    @Operation(summary = "Create or update daily attendance for a teaching assignment and date (MANAGER or assigned TEACHER)")
    public AttendanceSessionResponse saveDaily(
            @PathVariable Long assignmentId,
            @Valid @RequestBody DailyAttendanceRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return attendanceService.saveDailyAttendance(assignmentId, request, user);
    }

    @PostMapping("/assignments/{assignmentId}/daily/bulk")
    @Operation(summary = "Bulk-mark all actively enrolled students for a single day without affecting other dates")
    public AttendanceSessionResponse bulkMarkDay(
            @PathVariable Long assignmentId,
            @Valid @RequestBody BulkDayAttendanceRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return attendanceService.bulkMarkDay(assignmentId, request, user);
    }

    @GetMapping("/assignments/{assignmentId}/daily")
    @Operation(summary = "Get recorded daily attendance for an assignment and date")
    public AttendanceSessionResponse getDaily(
            @PathVariable Long assignmentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return attendanceService.getDailyAttendance(assignmentId, date, user);
    }

    @GetMapping("/assignments/{assignmentId}/grid")
    @Operation(summary = "Get term attendance grid (students x dates) with server-computed percentages and threshold alerts")
    public TermAttendanceGridResponse getTermGrid(
            @PathVariable Long assignmentId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return attendanceService.getTermGrid(assignmentId, user);
    }

    @GetMapping("/students/{studentId}/summary")
    @Operation(summary = "Get student attendance summary by subject (enforces student/guardian ownership server-side)")
    public StudentAttendanceSummaryResponse getStudentSummary(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long academicPeriodId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return attendanceService.getStudentSummary(studentId, academicPeriodId, user);
    }
}
