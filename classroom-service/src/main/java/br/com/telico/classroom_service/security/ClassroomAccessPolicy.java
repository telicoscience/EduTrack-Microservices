package br.com.telico.classroom_service.security;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.dto.TeachingAssignmentResponse;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.service.TeachingAssignmentService;

@Component
public class ClassroomAccessPolicy {

    private final TeacherRepository teacherRepository;
    private final TeachingAssignmentService assignmentService;
    private final StudentServiceClient studentServiceClient;

    public ClassroomAccessPolicy(
            TeacherRepository teacherRepository,
            TeachingAssignmentService assignmentService,
            StudentServiceClient studentServiceClient
    ) {
        this.teacherRepository = teacherRepository;
        this.assignmentService = assignmentService;
        this.studentServiceClient = studentServiceClient;
    }

    @Transactional(readOnly = true)
    public List<TeachingAssignmentResponse> listCurrentTeacherActiveAssignments(AuthenticatedUser user) {
        Teacher teacher = resolveActiveTeacher(user);
        return assignmentService.findAll(teacher.getId(), null, null, null, TeachingAssignmentStatus.ACTIVE);
    }

    public void assertCanReadStudentEnrollments(Long studentId, AuthenticatedUser user) {
        if (user.isManager() || user.isTeacher()) {
            return;
        }
        if (user.isStudent()) {
            Long ownStudentId = studentServiceClient.getCurrentStudentId();
            if (!ownStudentId.equals(studentId)) {
                throw new AccessDeniedException("Students can only view their own enrollments");
            }
            return;
        }
        if (user.isGuardian()) {
            Set<Long> allowedIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (!allowedIds.contains(studentId)) {
                throw new AccessDeniedException("Guardians can only view enrollments of actively linked dependents");
            }
            return;
        }
        throw new AccessDeniedException("Unsupported role");
    }

    public Long resolveStudentFilterForEnrollmentList(Long requestedStudentId, AuthenticatedUser user) {
        if (user.isManager() || user.isTeacher()) {
            return requestedStudentId;
        }
        if (user.isStudent()) {
            Long ownStudentId = studentServiceClient.getCurrentStudentId();
            if (requestedStudentId != null && !ownStudentId.equals(requestedStudentId)) {
                throw new AccessDeniedException("Students can only view their own enrollments");
            }
            return ownStudentId;
        }
        if (user.isGuardian()) {
            Set<Long> allowedIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (requestedStudentId != null) {
                if (!allowedIds.contains(requestedStudentId)) {
                    throw new AccessDeniedException("Guardians can only view enrollments of actively linked dependents");
                }
                return requestedStudentId;
            }
            return null;
        }
        throw new AccessDeniedException("Unsupported role");
    }

    public Set<Long> getAllowedGuardianStudentIds(AuthenticatedUser user) {
        return studentServiceClient.getCurrentGuardianActiveStudentIds();
    }

    public void assertCanAccessTeachingAssignment(TeachingAssignment assignment, AuthenticatedUser user) {
        if (user == null) {
            throw new AccessDeniedException("Authentication required");
        }
        if (user.isManager()) {
            return;
        }
        if (user.isTeacher()) {
            Teacher teacher = resolveActiveTeacher(user);
            if (!assignment.getTeacher().getId().equals(teacher.getId())) {
                throw new AccessDeniedException(
                        "Teachers can only access attendance and journals for their own active teaching assignments"
                );
            }
            return;
        }
        throw new AccessDeniedException("Only managers and the assigned teacher can access this class record");
    }

    public Long resolveCurrentTeacherIdOrNull(AuthenticatedUser user) {
        if (user == null || !user.isTeacher()) {
            return null;
        }
        return resolveActiveTeacher(user).getId();
    }

    private Teacher resolveActiveTeacher(AuthenticatedUser user) {
        Optional<Teacher> teacherOpt = teacherRepository.findByIdentityUserId(user.userId());
        if (teacherOpt.isEmpty() && user.linkedEntityId() != null) {
            teacherOpt = teacherRepository.findById(user.linkedEntityId())
                    .filter(t -> t.getIdentityUserId() == null || user.userId().equals(t.getIdentityUserId()));
        }
        Teacher teacher = teacherOpt.orElseThrow(
                () -> new AccessDeniedException("Teacher identity is not linked to an active teacher record")
        );
        if (!Boolean.TRUE.equals(teacher.getActive())) {
            throw new AccessDeniedException("Inactive teacher accounts cannot manage classroom activities");
        }
        return teacher;
    }
}
