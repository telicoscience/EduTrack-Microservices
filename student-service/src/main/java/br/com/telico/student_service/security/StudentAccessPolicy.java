package br.com.telico.student_service.security;

import java.util.List;
import java.util.Optional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.student_service.dto.GuardianRelationshipResponse;
import br.com.telico.student_service.dto.StudentResponse;
import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;
import br.com.telico.student_service.service.StudentService;

@Component
public class StudentAccessPolicy {

    private final StudentService studentService;
    private final StudentRepository studentRepository;
    private final GuardianRepository guardianRepository;
    private final GuardianStudentRelationshipRepository relationshipRepository;

    public StudentAccessPolicy(
            StudentService studentService,
            StudentRepository studentRepository,
            GuardianRepository guardianRepository,
            GuardianStudentRelationshipRepository relationshipRepository
    ) {
        this.studentService = studentService;
        this.studentRepository = studentRepository;
        this.guardianRepository = guardianRepository;
        this.relationshipRepository = relationshipRepository;
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> listAccessibleStudents(AuthenticatedUser user) {
        if (user.isManager()) {
            return studentService.findAll().stream().map(StudentResponse::full).toList();
        }
        if (user.isTeacher()) {
            return studentService.findAll().stream().map(StudentResponse::withoutCpf).toList();
        }
        if (user.isStudent()) {
            return resolveStudentForPrincipal(user)
                    .map(student -> List.of(StudentResponse.maskedCpf(student)))
                    .orElseGet(List::of);
        }
        if (user.isGuardian()) {
            Guardian guardian = resolveActiveGuardianForPrincipal(user);
            return relationshipRepository.findFiltered(guardian.getId(), null, RelationshipStatus.ACTIVE)
                    .stream()
                    .map(GuardianStudentRelationship::getStudent)
                    .map(StudentResponse::maskedCpf)
                    .toList();
        }
        throw new AccessDeniedException("Unsupported role");
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> searchStudents(String name, AuthenticatedUser user) {
        if (user.isManager()) {
            return studentService.searchByName(name).stream().map(StudentResponse::full).toList();
        }
        if (user.isTeacher()) {
            return studentService.searchByName(name).stream().map(StudentResponse::withoutCpf).toList();
        }
        throw new AccessDeniedException("Only managers and teachers can search students");
    }

    @Transactional(readOnly = true)
    public StudentResponse getAccessibleStudent(Long studentId, AuthenticatedUser user) {
        if (user.isManager()) {
            return StudentResponse.full(studentService.findById(studentId));
        }
        if (user.isTeacher()) {
            return StudentResponse.withoutCpf(studentService.findById(studentId));
        }
        if (user.isStudent()) {
            Student own = resolveStudentForPrincipal(user)
                    .orElseThrow(() -> new AccessDeniedException("Student identity is not linked to a student profile"));
            if (!own.getId().equals(studentId)) {
                throw new AccessDeniedException("Students can only access their own academic profile");
            }
            return StudentResponse.maskedCpf(own);
        }
        if (user.isGuardian()) {
            Guardian guardian = resolveActiveGuardianForPrincipal(user);
            boolean linked = relationshipRepository.existsByGuardianIdAndStudentIdAndStatus(
                    guardian.getId(),
                    studentId,
                    RelationshipStatus.ACTIVE
            );
            if (!linked) {
                throw new AccessDeniedException("Guardians can only access actively linked dependents");
            }
            return StudentResponse.maskedCpf(studentService.findById(studentId));
        }
        throw new AccessDeniedException("Unsupported role");
    }

    @Transactional(readOnly = true)
    public StudentResponse getCurrentStudentProfile(AuthenticatedUser user) {
        Student own = resolveStudentForPrincipal(user)
                .orElseThrow(() -> new AccessDeniedException("Student identity is not linked to a student profile"));
        return StudentResponse.maskedCpf(own);
    }

    @Transactional(readOnly = true)
    public List<GuardianRelationshipResponse> listCurrentGuardianActiveDependents(AuthenticatedUser user) {
        Guardian guardian = resolveActiveGuardianForPrincipal(user);
        return relationshipRepository.findFiltered(guardian.getId(), null, RelationshipStatus.ACTIVE)
                .stream()
                .map(GuardianRelationshipResponse::from)
                .toList();
    }

    private Optional<Student> resolveStudentForPrincipal(AuthenticatedUser user) {
        Optional<Student> byIdentity = studentRepository.findByIdentityUserId(user.userId());
        if (byIdentity.isPresent()) {
            return byIdentity;
        }
        if (user.linkedEntityId() != null) {
            return studentRepository.findById(user.linkedEntityId())
                    .filter(s -> s.getIdentityUserId() == null || user.userId().equals(s.getIdentityUserId()));
        }
        return Optional.empty();
    }

    private Guardian resolveActiveGuardianForPrincipal(AuthenticatedUser user) {
        Optional<Guardian> guardianOpt = guardianRepository.findByIdentityUserId(user.userId());
        if (guardianOpt.isEmpty() && user.linkedEntityId() != null) {
            guardianOpt = guardianRepository.findById(user.linkedEntityId())
                    .filter(g -> g.getIdentityUserId() == null || user.userId().equals(g.getIdentityUserId()));
        }
        Guardian guardian = guardianOpt.orElseThrow(
                () -> new AccessDeniedException("Guardian identity is not linked to an active guardian record")
        );
        if (!Boolean.TRUE.equals(guardian.getActive())) {
            throw new AccessDeniedException("Inactive guardian accounts cannot access dependent records");
        }
        return guardian;
    }
}
