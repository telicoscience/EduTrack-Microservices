package br.com.telico.notification_service.dto;

public record NotificationPreferenceRequest(
        Boolean inAppEnabled,
        Boolean announcementsEnabled,
        Boolean gradeAlertsEnabled,
        Boolean emailOptIn,
        Boolean pushOptIn
) {}
