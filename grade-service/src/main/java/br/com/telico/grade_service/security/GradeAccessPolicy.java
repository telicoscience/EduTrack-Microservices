package br.com.telico.grade_service.security;

import java.util.List;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import br.com.telico.grade_service.client.ClassroomServiceClient;
import br.com.telico.grade_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

@Component
public class GradeAccessPolicy {

    private final StudentServiceClient studentServiceClient;
    private final ClassroomServiceClient classroomServiceClient;

    public GradeAccessPolicy(
            StudentServiceClient studentServiceClient,
            ClassroomServiceClient classroomServiceClient
    ) {
        this.studentServiceClient = studentServiceClient;
        this.classroomServiceClient = classroomServiceClient;
    }

    public AuthenticatedUser currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        return null;
    }

    public void assertCanWriteAcademicScope(Long classroomId, Long subjectId, Long academicPeriodId) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager()) {
            return;
        }
        if (!caller.isTeacher()) {
            throw new AccessDeniedException("Only managers and assigned teachers can record or update grades");
        }
        List<TeachingAssignmentSummary> assignments = classroomServiceClient.getCurrentTeacherActiveAssignments();
        boolean assigned = assignments.stream().anyMatch(a ->
                "ACTIVE".equalsIgnoreCase(a.status())
                        && classroomId.equals(a.classroomId())
                        && subjectId.equals(a.subjectId())
                        && academicPeriodId.equals(a.academicPeriodId())
        );
        if (!assigned) {
            throw new AccessDeniedException(
                    "Teachers can only record or modify grades within their active teaching assignments"
            );
        }
    }

    public void assertCanRecordGradeForStudent(
            Long studentId, Long classroomId, Long subjectId, Long academicPeriodId
    ) {
        assertCanWriteAcademicScope(classroomId, subjectId, academicPeriodId);
        AuthenticatedUser caller = currentUser();
        if (caller != null && caller.isTeacher()
                && !classroomServiceClient.hasValidEnrollment(studentId, classroomId, academicPeriodId)) {
            throw new AccessDeniedException("Student does not have a valid enrollment in this assigned class and period");
        }
    }

    public void assertCanReadStudentAcademicData(Long studentId) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager() || caller.isTeacher()) {
            return;
        }
        if (caller.isStudent()) {
            Long ownStudentId = studentServiceClient.getCurrentStudentId();
            if (!ownStudentId.equals(studentId)) {
                throw new AccessDeniedException("Students can only view their own grades and report cards");
            }
            return;
        }
        if (caller.isGuardian()) {
            Set<Long> allowedStudentIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (!allowedStudentIds.contains(studentId)) {
                throw new AccessDeniedException("Guardians can only view grades of actively linked dependents");
            }
            return;
        }
        throw new AccessDeniedException("Unsupported role");
    }

    public void assertCanReadGrade(Grade grade) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager()) {
            return;
        }
        if (caller.isTeacher()) {
            assertCanWriteAcademicScope(grade.getClassroomId(), grade.getSubjectId(), grade.getAcademicPeriodId());
            return;
        }
        assertCanReadStudentAcademicData(grade.getStudentId());
        if (grade.getStatus() != GradeStatus.PUBLISHED) {
            throw new AccessDeniedException("Unpublished grades are not visible to students or guardians");
        }
    }

    public boolean mustRestrictToPublishedOnly() {
        AuthenticatedUser caller = currentUser();
        return caller != null && (caller.isStudent() || caller.isGuardian());
    }

    public List<Grade> filterAccessibleGrades(Long requestedStudentId, List<Grade> candidates) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager()) {
            return candidates;
        }
        if (caller.isTeacher()) {
            List<TeachingAssignmentSummary> assignments = classroomServiceClient.getCurrentTeacherActiveAssignments();
            return candidates.stream()
                    .filter(g -> assignments.stream().anyMatch(a ->
                            "ACTIVE".equalsIgnoreCase(a.status())
                                    && g.getClassroomId().equals(a.classroomId())
                                    && g.getSubjectId().equals(a.subjectId())
                                    && g.getAcademicPeriodId().equals(a.academicPeriodId())
                    ))
                    .toList();
        }
        if (caller.isStudent()) {
            Long ownId = studentServiceClient.getCurrentStudentId();
            if (requestedStudentId != null && !ownId.equals(requestedStudentId)) {
                throw new AccessDeniedException("Students can only view their own grades");
            }
            return candidates.stream()
                    .filter(g -> ownId.equals(g.getStudentId()) && g.getStatus() == GradeStatus.PUBLISHED)
                    .toList();
        }
        if (caller.isGuardian()) {
            Set<Long> allowedIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (requestedStudentId != null && !allowedIds.contains(requestedStudentId)) {
                throw new AccessDeniedException("Guardians can only view grades of actively linked dependents");
            }
            return candidates.stream()
                    .filter(g -> allowedIds.contains(g.getStudentId()) && g.getStatus() == GradeStatus.PUBLISHED)
                    .toList();
        }
        throw new AccessDeniedException("Unsupported role");
    }

    public List<TeachingAssignmentSummary> currentTeacherAssignmentsIfTeacher() {
        AuthenticatedUser caller = currentUser();
        if (caller != null && caller.isTeacher()) {
            return classroomServiceClient.getCurrentTeacherActiveAssignments();
        }
        return null;
    }
}
