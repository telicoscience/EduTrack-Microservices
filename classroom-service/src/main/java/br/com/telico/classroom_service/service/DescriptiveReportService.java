package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.BnccFieldOfExperience;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.EarlyChildhoodDescriptiveReport;
import br.com.telico.classroom_service.model.EducationModality;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EarlyChildhoodDescriptiveReportRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;

/**
 * Non-numeric BNCC Fields of Experience descriptive assessment workflow for Early Childhood
 * Education (Educação Infantil) and EJA stage/modality guardrails (Epic #138 / Issue #144).
 */
@Service
public class DescriptiveReportService {

    private final EarlyChildhoodDescriptiveReportRepository reportRepository;
    private final ClassroomRepository classroomRepository;

    public DescriptiveReportService(
            EarlyChildhoodDescriptiveReportRepository reportRepository,
            ClassroomRepository classroomRepository
    ) {
        this.reportRepository = reportRepository;
        this.classroomRepository = classroomRepository;
    }

    @Transactional
    public EarlyChildhoodDescriptiveReport createDraft(
            Long studentId,
            Long classroomId,
            Long academicPeriodId,
            BnccFieldOfExperience field,
            String narrativeText,
            boolean publishNow,
            AuthenticatedUser actor
    ) {
        if (studentId == null || classroomId == null || academicPeriodId == null || field == null
                || narrativeText == null || narrativeText.isBlank()) {
            throw new BusinessRuleException("studentId, classroomId, academicPeriodId, bnccFieldOfExperience, and narrativeText are required");
        }
        Classroom classroom = classroomRepository.findById(classroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom", classroomId));
        if (classroom.getEducationModality() != EducationModality.EARLY_CHILDHOOD) {
            throw new BusinessRuleException("BNCC descriptive reports are restricted to EARLY_CHILDHOOD classrooms");
        }

        Instant now = Instant.now();
        EarlyChildhoodDescriptiveReport report = new EarlyChildhoodDescriptiveReport();
        report.setStudentId(studentId);
        report.setClassroomId(classroomId);
        report.setAcademicPeriodId(academicPeriodId);
        report.setBnccFieldOfExperience(field);
        report.setNarrativeText(narrativeText.trim());
        report.setStatus(publishNow ? "PUBLISHED" : "DRAFT");
        report.setAuthoredByEmail(actor != null ? actor.email() : "system");
        report.setCreatedAt(now);
        report.setUpdatedAt(now);
        report.setPublishedAt(publishNow ? now : null);
        return reportRepository.saveAndFlush(report);
    }

    @Transactional
    public EarlyChildhoodDescriptiveReport publish(Long reportId) {
        EarlyChildhoodDescriptiveReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("EarlyChildhoodDescriptiveReport", reportId));
        Instant now = Instant.now();
        report.setStatus("PUBLISHED");
        report.setPublishedAt(now);
        report.setUpdatedAt(now);
        return reportRepository.saveAndFlush(report);
    }

    @Transactional(readOnly = true)
    public List<EarlyChildhoodDescriptiveReport> listByStudent(Long studentId, AuthenticatedUser caller) {
        boolean publishedOnly = caller != null && (caller.isStudent() || caller.isGuardian());
        if (publishedOnly) {
            return reportRepository.findByStudentIdAndStatusOrderByAcademicPeriodIdAscIdAsc(studentId, "PUBLISHED");
        }
        return reportRepository.findByStudentIdOrderByAcademicPeriodIdAscIdAsc(studentId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> validateNumericGradingAllowed(Long classroomId) {
        Classroom classroom = classroomRepository.findById(classroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom", classroomId));
        if (classroom.getEducationModality() == EducationModality.EARLY_CHILDHOOD) {
            throw new BusinessRuleException(
                    "LDB/BNCC guardrail: numeric grades are prohibited for EARLY_CHILDHOOD classrooms; use descriptive reports instead"
            );
        }
        return Map.of(
                "classroomId", classroom.getId(),
                "educationModality", classroom.getEducationModality().name(),
                "ejaStageSegment", classroom.getEjaStageSegment() != null ? classroom.getEjaStageSegment() : "",
                "numericGradingAllowed", true
        );
    }
}
