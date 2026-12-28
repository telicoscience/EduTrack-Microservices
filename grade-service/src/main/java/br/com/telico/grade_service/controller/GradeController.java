package br.com.telico.grade_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.dto.BatchGradeRequest;
import br.com.telico.grade_service.dto.BatchGradeResponse;
import br.com.telico.grade_service.dto.GradeHistoryResponse;
import br.com.telico.grade_service.dto.GradeResponse;
import br.com.telico.grade_service.dto.RecordGradeRequest;
import br.com.telico.grade_service.dto.StudentAverageResponse;
import br.com.telico.grade_service.dto.UpdateGradeRequest;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.service.GradeBatchService;
import br.com.telico.grade_service.service.GradeService;
import br.com.telico.grade_service.service.ReportCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/grades")
@Tag(name = "Grades", description = "Grade recording, optimistic concurrency updates, audit history and averages")
public class GradeController {

    private final GradeService gradeService;
    private final GradeBatchService gradeBatchService;
    private final ReportCardService reportCardService;

    public GradeController(
            GradeService gradeService,
            GradeBatchService gradeBatchService,
            ReportCardService reportCardService
    ) {
        this.gradeService = gradeService;
        this.gradeBatchService = gradeBatchService;
        this.reportCardService = reportCardService;
    }

    @GetMapping
    @Operation(summary = "List grades", description = "Filter by studentId, activityId, classroomId, subjectId, academicPeriodId and/or status.")
    public List<GradeResponse> findAll(
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long activityId,
            @RequestParam(required = false) Long classroomId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) GradeStatus status
    ) {
        return gradeService.findAll(studentId, activityId, classroomId, subjectId, academicPeriodId, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get grade by ID")
    public GradeResponse findById(@PathVariable Long id) {
        return gradeService.findById(id);
    }

    @GetMapping("/student/{studentId}")
    @Operation(summary = "List grades for a student")
    public List<GradeResponse> findByStudent(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) GradeStatus status
    ) {
        return gradeService.findAll(studentId, null, null, subjectId, academicPeriodId, status);
    }

    @GetMapping("/student/{studentId}/average")
    @Operation(summary = "Calculate student average", description = "Applies the active GradingPolicy while preserving zero distinctly from missing grades.")
    public StudentAverageResponse getStudentAverage(
            @PathVariable Long studentId,
            @RequestParam(required = false) Long academicPeriodId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(defaultValue = "false") boolean publishedOnly
    ) {
        return reportCardService.calculateStudentAverage(studentId, academicPeriodId, subjectId, publishedOnly);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get audit history for a grade")
    public List<GradeHistoryResponse> getGradeHistory(@PathVariable Long id) {
        return gradeService.findHistoryByGrade(id);
    }

    @GetMapping("/student/{studentId}/history")
    @Operation(summary = "Get grade audit history for a student")
    public List<GradeHistoryResponse> getStudentGradeHistory(@PathVariable Long studentId) {
        return gradeService.findHistoryByStudent(studentId);
    }

    @PostMapping
    @Operation(summary = "Record a grade", description = "Validates studentId in student-service and activityId in activity-service. Supports optional Idempotency-Key header, excused flag, and score null (pending) or >= 0.00 up to activity.maxScore.")
    public ResponseEntity<GradeResponse> record(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RecordGradeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gradeService.record(request, idempotencyKey));
    }

    @PostMapping("/batch")
    @Operation(summary = "Record or update a batch of grades with item-level partial success", description = "Saves each valid entry independently and returns 207 Multi-Status when some entries fail, preserving every confirmed grade.")
    public ResponseEntity<BatchGradeResponse> recordBatch(@Valid @RequestBody BatchGradeRequest request) {
        BatchGradeResponse result = gradeBatchService.processBatch(request);
        HttpStatus status = result.failedCount() > 0 ? HttpStatus.MULTI_STATUS : HttpStatus.OK;
        return ResponseEntity.status(status).body(result);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a grade", description = "Records an immutable GradeHistory audit entry and enforces optional expectedVersion optimistic locking.")
    public GradeResponse update(@PathVariable Long id, @Valid @RequestBody UpdateGradeRequest request) {
        return gradeService.update(id, request);
    }
}
