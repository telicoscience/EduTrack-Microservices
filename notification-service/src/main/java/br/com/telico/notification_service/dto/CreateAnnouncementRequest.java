package br.com.telico.notification_service.dto;

import br.com.telico.notification_service.model.NotificationAudience;

public record CreateAnnouncementRequest(
        String title,
        String message,
        NotificationAudience scope,
        Long classroomId,
        Long academicPeriodId,
        Long targetStudentId
) {}
