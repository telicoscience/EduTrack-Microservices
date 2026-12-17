package br.com.telico.student_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.student_service.dto.CreateGuardianRelationshipRequest;
import br.com.telico.student_service.dto.GuardianRelationshipResponse;
import br.com.telico.student_service.dto.RevokeGuardianRelationshipRequest;
import br.com.telico.student_service.exception.BusinessRuleException;
import br.com.telico.student_service.exception.DuplicateResourceException;
import br.com.telico.student_service.exception.ResourceNotFoundException;
import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.model.GuardianAccessScope;
import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;

@Service
public class GuardianRelationshipService {

    private final GuardianStudentRelationshipRepository relationshipRepository;
    private final GuardianService guardianService;
    private final StudentService studentService;

    public GuardianRelationshipService(
            GuardianStudentRelationshipRepository relationshipRepository,
            GuardianService guardianService,
            StudentService studentService
    ) {
        this.relationshipRepository = relationshipRepository;
        this.guardianService = guardianService;
        this.studentService = studentService;
    }

    @Transactional(readOnly = true)
    public List<GuardianRelationshipResponse> findAll(
            Long guardianId,
            Long studentId,
            RelationshipStatus status
    ) {
        return relationshipRepository.findFiltered(guardianId, studentId, status)
                .stream()
                .map(GuardianRelationshipResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GuardianRelationshipResponse> findGuardiansForStudent(Long studentId, boolean activeOnly) {
        studentService.findById(studentId);
        RelationshipStatus status = activeOnly ? RelationshipStatus.ACTIVE : null;
        return relationshipRepository.findFiltered(null, studentId, status)
                .stream()
                .map(GuardianRelationshipResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GuardianRelationshipResponse> findStudentsForGuardian(Long guardianId, boolean activeOnly) {
        guardianService.findEntityById(guardianId);
        RelationshipStatus status = activeOnly ? RelationshipStatus.ACTIVE : null;
        return relationshipRepository.findFiltered(guardianId, null, status)
                .stream()
                .map(GuardianRelationshipResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public GuardianRelationshipResponse findById(Long id) {
        GuardianStudentRelationship relationship = relationshipRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("GuardianStudentRelationship", id));
        return GuardianRelationshipResponse.from(relationship);
    }

    @Transactional
    public GuardianRelationshipResponse create(CreateGuardianRelationshipRequest request) {
        Guardian guardian = guardianService.findEntityById(request.getGuardianId());
        Student student = studentService.findById(request.getStudentId());

        if (!Boolean.TRUE.equals(guardian.getActive())) {
            throw new BusinessRuleException("Inactive guardian cannot be linked to a student");
        }

        boolean duplicate = relationshipRepository.existsByGuardianIdAndStudentIdAndStatus(
                guardian.getId(),
                student.getId(),
                RelationshipStatus.ACTIVE
        );
        if (duplicate) {
            throw new DuplicateResourceException(
                    "Active relationship already exists between guardian " + guardian.getId()
                            + " and student " + student.getId()
            );
        }

        GuardianStudentRelationship relationship = new GuardianStudentRelationship();
        relationship.setGuardian(guardian);
        relationship.setStudent(student);
        relationship.setRelationshipType(request.getRelationshipType());
        relationship.setPrimaryGuardian(Boolean.TRUE.equals(request.getPrimaryGuardian()));
        relationship.setAccessScope(
                request.getAccessScope() != null
                        ? request.getAccessScope()
                        : GuardianAccessScope.READ_ONLY_REPORT_CARD
        );
        relationship.setStatus(RelationshipStatus.ACTIVE);
        relationship.setStartedAt(request.getStartedAt() != null ? request.getStartedAt() : LocalDate.now());
        relationship.setCreatedAt(Instant.now());
        relationship.setActiveRelationshipKey(
                GuardianStudentRelationship.buildActiveKey(guardian.getId(), student.getId())
        );

        return GuardianRelationshipResponse.from(relationshipRepository.saveAndFlush(relationship));
    }

    @Transactional
    public GuardianRelationshipResponse revoke(Long id, RevokeGuardianRelationshipRequest request) {
        GuardianStudentRelationship relationship = relationshipRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("GuardianStudentRelationship", id));

        if (relationship.getStatus() == RelationshipStatus.REVOKED) {
            throw new BusinessRuleException("Guardian-student relationship is already REVOKED");
        }

        relationship.setStatus(RelationshipStatus.REVOKED);
        relationship.setActiveRelationshipKey(null);
        relationship.setEndedAt(LocalDate.now());
        if (request != null && request.getReason() != null && !request.getReason().trim().isEmpty()) {
            relationship.setRevocationReason(request.getReason().trim());
        } else {
            relationship.setRevocationReason("Revoked administratively");
        }

        return GuardianRelationshipResponse.from(relationshipRepository.saveAndFlush(relationship));
    }
}
