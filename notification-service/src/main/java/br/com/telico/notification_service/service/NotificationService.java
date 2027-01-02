package br.com.telico.notification_service.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.notification_service.dto.CreateAnnouncementRequest;
import br.com.telico.notification_service.dto.NotificationPreferenceRequest;
import br.com.telico.notification_service.dto.NotificationPreferenceResponse;
import br.com.telico.notification_service.dto.NotificationResponse;
import br.com.telico.notification_service.dto.UnreadCountResponse;
import br.com.telico.notification_service.exception.ResourceNotFoundException;
import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.model.NotificationDeliveryStatus;
import br.com.telico.notification_service.model.NotificationPreference;
import br.com.telico.notification_service.repository.NotificationPreferenceRepository;
import br.com.telico.notification_service.repository.NotificationRepository;
import br.com.telico.notification_service.security.AuthenticatedUser;
import br.com.telico.notification_service.security.NotificationAccessPolicy;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationAccessPolicy accessPolicy;
    private final NotificationPreferenceRepository preferenceRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationAccessPolicy accessPolicy
    ) {
        this(notificationRepository, accessPolicy, null);
    }

    @Autowired
    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationAccessPolicy accessPolicy,
            NotificationPreferenceRepository preferenceRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.accessPolicy = accessPolicy;
        this.preferenceRepository = preferenceRepository;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> findAll(Long studentId, String eventType, boolean unreadOnly) {
        String normalizedEventType = (eventType == null || eventType.isBlank()) ? null : eventType.trim();
        List<Notification> candidates = notificationRepository.findFiltered(studentId, normalizedEventType, unreadOnly);
        return accessPolicy.filterAccessible(studentId, candidates)
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public NotificationResponse findById(Long id) {
        Notification notification = findEntity(id);
        accessPolicy.assertCanAccess(notification);
        return NotificationResponse.from(notification);
    }

    @Transactional
    public NotificationResponse markAsRead(Long id) {
        Notification notification = findEntity(id);
        accessPolicy.assertCanAccess(notification);
        if (!notification.isRead()) {
            AuthenticatedUser caller = accessPolicy.currentUser();
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notification.setReadByUserId(caller != null ? caller.userId() : "system");
            notification = notificationRepository.saveAndFlush(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse countUnread(Long studentId) {
        List<Notification> unread = notificationRepository.findFiltered(studentId, null, true);
        long count = accessPolicy.filterAccessible(studentId, unread).size();
        return new UnreadCountResponse(count);
    }

    @Transactional
    public NotificationResponse publishAnnouncement(CreateAnnouncementRequest request) {
        AuthenticatedUser caller = accessPolicy.currentUser();
        if (caller != null && !caller.isManager()) {
            throw new AccessDeniedException("Only MANAGER users can publish institutional announcements");
        }
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new IllegalArgumentException("Announcement title is required");
        }
        if (request.message() == null || request.message().isBlank()) {
            throw new IllegalArgumentException("Announcement message is required");
        }
        String title = request.title().trim();
        String message = request.message().trim();
        if (title.length() > 200) {
            throw new IllegalArgumentException("Announcement title must be at most 200 characters");
        }
        if (message.length() > 1000) {
            throw new IllegalArgumentException("Announcement message must be at most 1000 characters");
        }

        NotificationAudience scope = request.scope() != null ? request.scope() : NotificationAudience.SCHOOL_ALL;
        if (scope != NotificationAudience.SCHOOL_ALL && scope != NotificationAudience.CLASSROOM_SCOPE) {
            throw new IllegalArgumentException("Announcement scope must be SCHOOL_ALL or CLASSROOM_SCOPE");
        }
        if (scope == NotificationAudience.CLASSROOM_SCOPE && request.classroomId() == null) {
            throw new IllegalArgumentException("classroomId is required for CLASSROOM_SCOPE announcements");
        }

        Instant now = Instant.now();
        Notification notification = new Notification();
        notification.setEventId("announcement-" + UUID.randomUUID());
        notification.setEventType("announcement.published");
        notification.setAudience(scope);
        notification.setClassroomId(request.classroomId());
        notification.setAcademicPeriodId(request.academicPeriodId());
        notification.setStudentId(request.targetStudentId());
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setDeliveryStatus(NotificationDeliveryStatus.DELIVERED);
        notification.setOccurredAt(now);
        notification.setCreatedAt(now);

        Notification saved = notificationRepository.saveAndFlush(notification);
        return NotificationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public NotificationPreferenceResponse getPreferencesForCaller() {
        AuthenticatedUser caller = requireAuthenticatedCaller();
        NotificationPreference pref = preferenceRepository.findById(caller.userId())
                .orElseGet(() -> new NotificationPreference(caller.userId()));
        return NotificationPreferenceResponse.from(pref);
    }

    @Transactional
    public NotificationPreferenceResponse updatePreferencesForCaller(NotificationPreferenceRequest request) {
        AuthenticatedUser caller = requireAuthenticatedCaller();
        if (request == null) {
            throw new IllegalArgumentException("Preference update payload is required");
        }
        NotificationPreference pref = preferenceRepository.findById(caller.userId())
                .orElseGet(() -> new NotificationPreference(caller.userId()));
        if (request.inAppEnabled() != null) {
            pref.setInAppEnabled(request.inAppEnabled());
        }
        if (request.announcementsEnabled() != null) {
            pref.setAnnouncementsEnabled(request.announcementsEnabled());
        }
        if (request.gradeAlertsEnabled() != null) {
            pref.setGradeAlertsEnabled(request.gradeAlertsEnabled());
        }
        if (request.emailOptIn() != null) {
            pref.setEmailOptIn(request.emailOptIn());
        }
        if (request.pushOptIn() != null) {
            pref.setPushOptIn(request.pushOptIn());
        }
        pref.setUpdatedAt(Instant.now());
        NotificationPreference saved = preferenceRepository.saveAndFlush(pref);
        return NotificationPreferenceResponse.from(saved);
    }

    private AuthenticatedUser requireAuthenticatedCaller() {
        AuthenticatedUser caller = accessPolicy.currentUser();
        if (caller == null || caller.userId() == null || caller.userId().isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }
        return caller;
    }

    private Notification findEntity(Long id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
    }
}
