package br.com.telico.classroom_service.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.dto.BatchMakeUpPreviewResponse;
import br.com.telico.classroom_service.dto.BatchMakeUpRequest;
import br.com.telico.classroom_service.dto.BatchMakeUpResultResponse;
import br.com.telico.classroom_service.dto.CalendarEventRequest;
import br.com.telico.classroom_service.dto.CalendarEventResponse;
import br.com.telico.classroom_service.service.SchoolCalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/calendar-events")
@Tag(name = "School Calendar", description = "School calendar events and batch make-up / instructional Saturday scheduling")
public class SchoolCalendarController {

    private final SchoolCalendarService calendarService;

    public SchoolCalendarController(SchoolCalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping
    @Operation(summary = "List school calendar events (supports period, classroom inheritance, school and date range filters)")
    public List<CalendarEventResponse> listEvents(
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) String schoolCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        return calendarService.listEvents(academicPeriodId, classroomId, schoolCode, fromDate, toDate, includeInactive);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a school calendar event by ID")
    public CalendarEventResponse getById(@PathVariable Long id) {
        return calendarService.getById(id);
    }

    @PostMapping
    @Operation(summary = "Create a single school-wide or classroom-specific calendar event (MANAGER only)")
    public ResponseEntity<CalendarEventResponse> createEvent(@Valid @RequestBody CalendarEventRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(calendarService.createEvent(request));
    }

    @PostMapping("/batch-makeup/preview")
    @Operation(summary = "Preview batch make-up / instructional Saturday destinations and conflicts without saving (MANAGER only)")
    public BatchMakeUpPreviewResponse previewBatchMakeUp(@Valid @RequestBody BatchMakeUpRequest request) {
        return calendarService.previewBatchMakeUp(request);
    }

    @PostMapping("/batch-makeup")
    @Operation(summary = "Atomically create make-up / instructional Saturday events for selected classrooms (MANAGER only)")
    public ResponseEntity<BatchMakeUpResultResponse> applyBatchMakeUp(@Valid @RequestBody BatchMakeUpRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(calendarService.applyBatchMakeUp(request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft-cancel a calendar event while preserving historical record (MANAGER only)")
    public CalendarEventResponse cancelEvent(@PathVariable Long id) {
        return calendarService.cancelEvent(id);
    }
}
