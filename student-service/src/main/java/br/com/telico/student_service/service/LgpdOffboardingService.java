package br.com.telico.student_service.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.student_service.exception.BusinessRuleException;
import br.com.telico.student_service.exception.StudentNotFoundException;
import br.com.telico.student_service.model.DataAccessAuditLog;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.DataAccessAuditLogRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;
import br.com.telico.student_service.security.AuthenticatedUser;

/**
 * LGPD personal data audit trail, portable offboarding export, and retention-aware
 * two-step anonymization controls (Epic #138 / Issue #140).
 */
@Service
public class LgpdOffboardingService {

    private final StudentRepository studentRepository;
    private final GuardianStudentRelationshipRepository relationshipRepository;
    private final DataAccessAuditLogRepository auditLogRepository;

    public LgpdOffboardingService(
            StudentRepository studentRepository,
            GuardianStudentRelationshipRepository relationshipRepository,
            DataAccessAuditLogRepository auditLogRepository
    ) {
        this.studentRepository = studentRepository;
        this.relationshipRepository = relationshipRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void recordAudit(String entityType, Long entityId, String action, String details) {
        AuthenticatedUser actor = currentUser();
        auditLogRepository.save(new DataAccessAuditLog(
                entityType,
                entityId,
                action,
                actor != null ? actor.userId() : "system",
                actor != null ? actor.email() : "system",
                details,
                Instant.now()
        ));
    }

    @Transactional(readOnly = true)
    public List<DataAccessAuditLog> listRecentAuditLogs() {
        return auditLogRepository.findTop100ByOrderByOccurredAtDescIdDesc();
    }

    @Transactional
    public Map<String, Object> exportStudentPortabilityBundle(Long studentId) {
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new StudentNotFoundException(studentId));
        List<GuardianStudentRelationship> rels = relationshipRepository.findFiltered(null, studentId, null);
        recordAudit("STUDENT", studentId, "LGPD_EXPORT", "Authorized portability/offboarding export generated");
        List<DataAccessAuditLog> trail = auditLogRepository
                .findByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc("STUDENT", studentId);

        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("exportedAt", Instant.now().toString());
        bundle.put("legalNotice", "LGPD Art. 18 portability bundle; statutory academic history retained per LDB/MEC.");
        bundle.put("studentId", student.getId());
        bundle.put("name", student.getName());
        bundle.put("registration", student.getRegistration());
        bundle.put("grade", student.getGrade());
        bundle.put("classGroup", student.getClassGroup());
        bundle.put("shift", student.getShift());
        bundle.put("status", student.getStatus());
        bundle.put("guardianLinksCount", rels.size());
        bundle.put("auditEntriesCount", trail.size());
        return bundle;
    }

    @Transactional
    public Map<String, Object> anonymizeStudentForExit(Long studentId, boolean confirmAnonymization, String reason) {
        if (!confirmAnonymization) {
            throw new BusinessRuleException("Two-step confirmation required: set confirmAnonymization=true");
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("Audit reason is required for LGPD anonymization");
        }
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new StudentNotFoundException(studentId));

        // Revoke active guardian links cleanly without deleting historical FK integrity
        List<GuardianStudentRelationship> rels = relationshipRepository.findFiltered(null, studentId, null);
        int revokedLinks = 0;
        for (GuardianStudentRelationship rel : rels) {
            if (rel.getStatus() == RelationshipStatus.ACTIVE) {
                rel.setStatus(RelationshipStatus.REVOKED);
                rel.setActiveRelationshipKey(null);
                rel.setEndedAt(java.time.LocalDate.now());
                rel.setRevocationReason("LGPD offboarding anonymization");
                relationshipRepository.save(rel);
                revokedLinks++;
            }
        }

        // Scrub direct PII while preserving student_id for statutory academic transcript integrity
        student.setName("ANONYMIZED STUDENT #" + studentId);
        student.setCpf(null);
        student.setGuardianName(null);
        student.setIdentityUserId(null);
        student.setStatus("ANONYMIZED");
        studentRepository.save(student);

        recordAudit("STUDENT", studentId, "LGPD_ANONYMIZE", reason.trim());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", studentId);
        result.put("status", "ANONYMIZED");
        result.put("revokedGuardianLinks", revokedLinks);
        result.put("anonymizedAt", Instant.now().toString());
        result.put("statutoryRetentionNote", "Numeric academic record IDs retained without direct PII per LDB/MEC.");
        return result;
    }

    private AuthenticatedUser currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        return null;
    }
}
