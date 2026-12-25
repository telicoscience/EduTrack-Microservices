package br.com.telico.notification_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.notification_service.model.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    boolean existsByEventId(String eventId);

    Optional<Notification> findByEventId(String eventId);

    @Query("""
            SELECT n FROM Notification n
            WHERE (:studentId IS NULL OR n.studentId = :studentId)
              AND (:eventType IS NULL OR n.eventType = :eventType)
              AND (:unreadOnly = false OR n.read = false)
            ORDER BY n.createdAt DESC, n.id DESC
            """)
    List<Notification> findFiltered(
            @Param("studentId") Long studentId,
            @Param("eventType") String eventType,
            @Param("unreadOnly") boolean unreadOnly
    );
}
