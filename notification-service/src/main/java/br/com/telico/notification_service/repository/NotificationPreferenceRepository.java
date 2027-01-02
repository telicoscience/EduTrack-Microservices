package br.com.telico.notification_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.notification_service.model.NotificationPreference;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, String> {
}
