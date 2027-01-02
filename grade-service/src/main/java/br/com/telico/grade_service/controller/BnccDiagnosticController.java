package br.com.telico.grade_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.model.BnccDiagnosticOutcome;
import br.com.telico.grade_service.model.ReinforcementTrack;
import br.com.telico.grade_service.service.BnccDiagnosticService;
import br.com.telico.grade_service.service.BnccDiagnosticService.ClassroomSkillMapResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/analytics")
@Tag(name = "BNCC Diagnostics & Reinforcement", description = "Non-summative BNCC skill mastery maps and assignable reinforcement tracks (#145)")
public class BnccDiagnosticController {

    public record RecordDiagnosticRequest(
            Long studentId,
            Long classroomId,
            Long academicPeriodId,
            String bnccSkillCode,
            String masteryLevel,
            String notes
    ) {}

    public record AssignTrackRequest(
            Long studentId,
            Long classroomId,
            String bnccSkillCode,
            String title,
            String instructions
    ) {}

    private final BnccDiagnosticService service;

    public BnccDiagnosticController(BnccDiagnosticService service) {
        this.service = service;
    }

    @PostMapping("/bncc-diagnostics")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a non-summative BNCC skill mastery diagnostic outcome (MANAGER/TEACHER)")
    public BnccDiagnosticOutcome recordDiagnostic(@RequestBody RecordDiagnosticRequest req) {
        return service.recordOutcome(req.studentId(), req.classroomId(), req.academicPeriodId(),
                req.bnccSkillCode(), req.masteryLevel(), req.notes());
    }

    @GetMapping("/bncc-diagnostics/classroom/{classroomId}/skill-map")
    @Operation(summary = "Aggregate classroom BNCC skill mastery map (MANAGER/TEACHER)")
    public ClassroomSkillMapResponse getClassroomSkillMap(@PathVariable Long classroomId) {
        return service.getClassroomSkillMap(classroomId);
    }

    @GetMapping("/bncc-diagnostics/student/{studentId}/skill-map")
    @Operation(summary = "Get student BNCC diagnostic outcomes enforcing RBAC and student/guardian ownership")
    public List<BnccDiagnosticOutcome> getStudentSkillMap(@PathVariable Long studentId) {
        return service.getStudentSkillMap(studentId);
    }

    @PostMapping("/reinforcement-tracks")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Assign a targeted BNCC reinforcement track without altering summative grade weights (MANAGER/TEACHER)")
    public ReinforcementTrack assignTrack(@RequestBody AssignTrackRequest req) {
        return service.assignTrack(req.studentId(), req.classroomId(), req.bnccSkillCode(), req.title(), req.instructions());
    }

    @PatchMapping("/reinforcement-tracks/{id}/complete")
    @Operation(summary = "Mark a reinforcement track as COMPLETED (MANAGER/TEACHER)")
    public ReinforcementTrack completeTrack(@PathVariable Long id) {
        return service.completeTrack(id);
    }

    @GetMapping("/reinforcement-tracks/student/{studentId}")
    @Operation(summary = "List reinforcement tracks assigned to a student (RBAC & ownership isolated)")
    public List<ReinforcementTrack> listTracks(@PathVariable Long studentId) {
        return service.listTracksByStudent(studentId);
    }
}
