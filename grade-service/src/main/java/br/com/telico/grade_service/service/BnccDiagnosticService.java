package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;
import br.com.telico.grade_service.model.BnccDiagnosticOutcome;
import br.com.telico.grade_service.model.ReinforcementTrack;
import br.com.telico.grade_service.repository.BnccDiagnosticOutcomeRepository;
import br.com.telico.grade_service.repository.ReinforcementTrackRepository;
import br.com.telico.grade_service.security.AuthenticatedUser;
import br.com.telico.grade_service.security.GradeAccessPolicy;

/**
 * Non-summative BNCC diagnostic assessments, classroom/student mastery skill maps,
 * and assignable reinforcement tracks strictly isolated from official summative grade weights (#145).
 */
@Service
public class BnccDiagnosticService {

    private static final Set<String> VALID_MASTERY = Set.of("NOT_STARTED", "DEVELOPING", "CONSOLIDATED");

    public record SkillSummary(
            String bnccSkillCode,
            int totalEvaluated,
            int notStartedCount,
            int developingCount,
            int consolidatedCount,
            BigDecimal consolidationRatePct
    ) {}

    public record ClassroomSkillMapResponse(
            Long classroomId,
            boolean affectsSummativeGrades,
            int totalRecords,
            List<SkillSummary> skills
    ) {}

    private final BnccDiagnosticOutcomeRepository diagnosticRepository;
    private final ReinforcementTrackRepository trackRepository;
    private final GradeAccessPolicy accessPolicy;

    public BnccDiagnosticService(
            BnccDiagnosticOutcomeRepository diagnosticRepository,
            ReinforcementTrackRepository trackRepository,
            GradeAccessPolicy accessPolicy
    ) {
        this.diagnosticRepository = diagnosticRepository;
        this.trackRepository = trackRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional
    public BnccDiagnosticOutcome recordOutcome(
            Long studentId,
            Long classroomId,
            Long academicPeriodId,
            String bnccSkillCode,
            String masteryLevel,
            String notes
    ) {
        if (studentId == null || classroomId == null || academicPeriodId == null
                || bnccSkillCode == null || bnccSkillCode.isBlank()
                || masteryLevel == null || masteryLevel.isBlank()) {
            throw new BusinessRuleException("studentId, classroomId, academicPeriodId, bnccSkillCode, and masteryLevel are required");
        }
        String normalizedMastery = masteryLevel.trim().toUpperCase();
        if (!VALID_MASTERY.contains(normalizedMastery)) {
            throw new BusinessRuleException("masteryLevel must be one of " + VALID_MASTERY);
        }
        AuthenticatedUser caller = accessPolicy.currentUser();
        BnccDiagnosticOutcome entity = new BnccDiagnosticOutcome();
        entity.setStudentId(studentId);
        entity.setClassroomId(classroomId);
        entity.setAcademicPeriodId(academicPeriodId);
        entity.setBnccSkillCode(bnccSkillCode.trim().toUpperCase());
        entity.setMasteryLevel(normalizedMastery);
        entity.setNotes(notes != null ? notes.trim() : null);
        entity.setRecordedByEmail(caller != null ? caller.email() : "system");
        entity.setRecordedAt(Instant.now());
        return diagnosticRepository.saveAndFlush(entity);
    }

    @Transactional(readOnly = true)
    public ClassroomSkillMapResponse getClassroomSkillMap(Long classroomId) {
        List<BnccDiagnosticOutcome> outcomes = diagnosticRepository.findByClassroomIdOrderByBnccSkillCodeAscIdAsc(classroomId);
        Map<String, List<BnccDiagnosticOutcome>> grouped = new LinkedHashMap<>();
        for (BnccDiagnosticOutcome o : outcomes) {
            grouped.computeIfAbsent(o.getBnccSkillCode(), k -> new ArrayList<>()).add(o);
        }
        List<SkillSummary> skills = new ArrayList<>();
        for (Map.Entry<String, List<BnccDiagnosticOutcome>> e : grouped.entrySet()) {
            int ns = 0, dev = 0, con = 0;
            for (BnccDiagnosticOutcome o : e.getValue()) {
                switch (o.getMasteryLevel()) {
                    case "NOT_STARTED" -> ns++;
                    case "DEVELOPING" -> dev++;
                    case "CONSOLIDATED" -> con++;
                    default -> {}
                }
            }
            int total = e.getValue().size();
            BigDecimal rate = total == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(con * 100.0 / total).setScale(2, RoundingMode.HALF_UP);
            skills.add(new SkillSummary(e.getKey(), total, ns, dev, con, rate));
        }
        return new ClassroomSkillMapResponse(classroomId, false, outcomes.size(), skills);
    }

    @Transactional(readOnly = true)
    public List<BnccDiagnosticOutcome> getStudentSkillMap(Long studentId) {
        accessPolicy.assertCanReadStudentAcademicData(studentId);
        return diagnosticRepository.findByStudentIdOrderByBnccSkillCodeAscIdAsc(studentId);
    }

    @Transactional
    public ReinforcementTrack assignTrack(
            Long studentId,
            Long classroomId,
            String bnccSkillCode,
            String title,
            String instructions
    ) {
        if (studentId == null || classroomId == null || bnccSkillCode == null || bnccSkillCode.isBlank()
                || title == null || title.isBlank()) {
            throw new BusinessRuleException("studentId, classroomId, bnccSkillCode, and title are required");
        }
        AuthenticatedUser caller = accessPolicy.currentUser();
        ReinforcementTrack track = new ReinforcementTrack();
        track.setStudentId(studentId);
        track.setClassroomId(classroomId);
        track.setBnccSkillCode(bnccSkillCode.trim().toUpperCase());
        track.setTitle(title.trim());
        track.setInstructions(instructions != null ? instructions.trim() : null);
        track.setStatus("ASSIGNED");
        track.setAssignedByEmail(caller != null ? caller.email() : "system");
        track.setAssignedAt(Instant.now());
        return trackRepository.saveAndFlush(track);
    }

    @Transactional
    public ReinforcementTrack completeTrack(Long trackId) {
        ReinforcementTrack track = trackRepository.findById(trackId)
                .orElseThrow(() -> new ResourceNotFoundException("ReinforcementTrack", trackId));
        track.setStatus("COMPLETED");
        track.setCompletedAt(Instant.now());
        return trackRepository.saveAndFlush(track);
    }

    @Transactional(readOnly = true)
    public List<ReinforcementTrack> listTracksByStudent(Long studentId) {
        accessPolicy.assertCanReadStudentAcademicData(studentId);
        return trackRepository.findByStudentIdOrderByAssignedAtDescIdDesc(studentId);
    }
}
