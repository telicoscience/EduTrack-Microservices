package br.com.telico.classroom_service.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.model.BnccFieldOfExperience;
import br.com.telico.classroom_service.model.EarlyChildhoodDescriptiveReport;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.DescriptiveReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/reports/descriptive")
@Tag(name = "Early Childhood & EJA Modalities", description = "BNCC Fields of Experience descriptive reports and LDB non-numeric guardrails (#144)")
public class DescriptiveReportController {

    public record CreateDescriptiveReportRequest(
            Long studentId,
            Long classroomId,
            Long academicPeriodId,
            BnccFieldOfExperience bnccFieldOfExperience,
            String narrativeText,
            boolean publishNow
    ) {}

    private final DescriptiveReportService service;

    public DescriptiveReportController(DescriptiveReportService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a BNCC Field of Experience descriptive assessment for an EARLY_CHILDHOOD classroom (MANAGER/TEACHER)")
    public EarlyChildhoodDescriptiveReport create(
            @RequestBody CreateDescriptiveReportRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return service.createDraft(
                request.studentId(),
                request.classroomId(),
                request.academicPeriodId(),
                request.bnccFieldOfExperience(),
                request.narrativeText(),
                request.publishNow(),
                user
        );
    }

    @PatchMapping("/{id}/publish")
    @Operation(summary = "Publish a drafted descriptive report so guardians can view it (MANAGER/TEACHER)")
    public EarlyChildhoodDescriptiveReport publish(@PathVariable Long id) {
        return service.publish(id);
    }

    @GetMapping("/student/{studentId}")
    @Operation(summary = "List descriptive reports for a student (students/guardians see strictly PUBLISHED reports)")
    public List<EarlyChildhoodDescriptiveReport> listByStudent(
            @PathVariable Long studentId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return service.listByStudent(studentId, user);
    }

    @GetMapping("/classrooms/{classroomId}/numeric-grading-check")
    @Operation(summary = "Verify whether numeric grading is permitted for the classroom modality (rejects EARLY_CHILDHOOD with 400)")
    public Map<String, Object> validateNumericGrading(@PathVariable Long classroomId) {
        return service.validateNumericGradingAllowed(classroomId);
    }
}
