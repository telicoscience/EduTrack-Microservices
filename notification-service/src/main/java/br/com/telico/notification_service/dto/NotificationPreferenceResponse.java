package br.com.telico.notification_service.dto;

import java.time.Instant;

import br.com.telico.notification_service.model.NotificationPreference;

public record NotificationPreferenceResponse(
        String userId,
        boolean inAppEnabled,
        boolean announcementsEnabled,
        boolean gradeAlertsEnabled,
        boolean emailOptIn,
        boolean pushOptIn,
        boolean externalChannelsActive,
        Instant updatedAt
) {
    public static NotificationPreferenceResponse from(NotificationPreference pref) {
        return new NotificationPreferenceResponse(
                pref.getUserId(),
                pref.isInAppEnabled(),
                pref.isAnnouncementsEnabled(),
                pref.isGradeAlertsEnabled(),
                pref.isEmailOptIn(),
                pref.isPushOptIn(),
                false,
                pref.getUpdatedAt()
        );
    }
}
