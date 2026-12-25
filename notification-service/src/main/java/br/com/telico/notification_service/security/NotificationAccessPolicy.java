package br.com.telico.notification_service.security;

import java.util.List;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import br.com.telico.notification_service.client.ClassroomServiceClient;
import br.com.telico.notification_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.notification_service.client.StudentServiceClient;
import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;

@Component
public class NotificationAccessPolicy {

    private final StudentServiceClient studentServiceClient;
    private final ClassroomServiceClient classroomServiceClient;

    public NotificationAccessPolicy(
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

    public List<Notification> filterAccessible(Long requestedStudentId, List<Notification> candidates) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager()) {
            return candidates;
        }
        if (caller.isTeacher()) {
            List<TeachingAssignmentSummary> assignments = classroomServiceClient.getCurrentTeacherActiveAssignments();
            return candidates.stream()
                    .filter(n -> matchesTeacherAssignments(n, assignments))
                    .toList();
        }
        if (caller.isStudent()) {
            Long ownStudentId = studentServiceClient.getCurrentStudentId();
            if (requestedStudentId != null && !ownStudentId.equals(requestedStudentId)) {
                throw new AccessDeniedException("Students can only view their own notifications");
            }
            return candidates.stream()
                    .filter(n -> n.getAudience() == NotificationAudience.STUDENT_AND_GUARDIAN
                            && ownStudentId.equals(n.getStudentId()))
                    .toList();
        }
        if (caller.isGuardian()) {
            Set<Long> allowedStudentIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (requestedStudentId != null && !allowedStudentIds.contains(requestedStudentId)) {
                throw new AccessDeniedException("Guardians can only view notifications of actively linked dependents");
            }
            return candidates.stream()
                    .filter(n -> n.getAudience() == NotificationAudience.STUDENT_AND_GUARDIAN
                            && n.getStudentId() != null
                            && allowedStudentIds.contains(n.getStudentId()))
                    .toList();
        }
        throw new AccessDeniedException("Unsupported role");
    }

    public void assertCanAccess(Notification notification) {
        AuthenticatedUser caller = currentUser();
        if (caller == null || caller.isManager()) {
            return;
        }
        if (caller.isTeacher()) {
            List<TeachingAssignmentSummary> assignments = classroomServiceClient.getCurrentTeacherActiveAssignments();
            if (!matchesTeacherAssignments(notification, assignments)) {
                throw new AccessDeniedException("Teachers can only access notifications within their active teaching assignments");
            }
            return;
        }
        if (caller.isStudent()) {
            Long ownStudentId = studentServiceClient.getCurrentStudentId();
            if (notification.getAudience() != NotificationAudience.STUDENT_AND_GUARDIAN
                    || !ownStudentId.equals(notification.getStudentId())) {
                throw new AccessDeniedException("Students can only access their own published notifications");
            }
            return;
        }
        if (caller.isGuardian()) {
            Set<Long> allowedStudentIds = studentServiceClient.getCurrentGuardianActiveStudentIds();
            if (notification.getAudience() != NotificationAudience.STUDENT_AND_GUARDIAN
                    || notification.getStudentId() == null
                    || !allowedStudentIds.contains(notification.getStudentId())) {
                throw new AccessDeniedException("Guardians can only access published notifications of actively linked dependents");
            }
            return;
        }
        throw new AccessDeniedException("Unsupported role");
    }

    private boolean matchesTeacherAssignments(Notification notification, List<TeachingAssignmentSummary> assignments) {
        if (notification.getClassroomId() == null
                || notification.getSubjectId() == null
                || notification.getAcademicPeriodId() == null) {
            return false;
        }
        return assignments.stream().anyMatch(a ->
                "ACTIVE".equalsIgnoreCase(a.status())
                        && notification.getClassroomId().equals(a.classroomId())
                        && notification.getSubjectId().equals(a.subjectId())
                        && notification.getAcademicPeriodId().equals(a.academicPeriodId())
        );
    }
}
