package br.com.telico.notification_service.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.notification_service.dto.NotificationResponse;
import br.com.telico.notification_service.dto.UnreadCountResponse;
import br.com.telico.notification_service.exception.ResourceNotFoundException;
import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.repository.NotificationRepository;
import br.com.telico.notification_service.security.AuthenticatedUser;
import br.com.telico.notification_service.security.NotificationAccessPolicy;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationAccessPolicy accessPolicy;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationAccessPolicy accessPolicy
    ) {
        this.notificationRepository = notificationRepository;
        this.accessPolicy = accessPolicy;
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

    private Notification findEntity(Long id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
    }
}
