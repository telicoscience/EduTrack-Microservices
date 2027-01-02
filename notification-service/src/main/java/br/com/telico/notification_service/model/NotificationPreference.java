package br.com.telico.notification_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {

    @Id
    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled = true;

    @Column(name = "announcements_enabled", nullable = false)
    private boolean announcementsEnabled = true;

    @Column(name = "grade_alerts_enabled", nullable = false)
    private boolean gradeAlertsEnabled = true;

    @Column(name = "email_opt_in", nullable = false)
    private boolean emailOptIn = false;

    @Column(name = "push_opt_in", nullable = false)
    private boolean pushOptIn = false;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public NotificationPreference() {
    }

    public NotificationPreference(String userId) {
        this.userId = userId;
        this.updatedAt = Instant.now();
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public boolean isInAppEnabled() {
        return inAppEnabled;
    }

    public void setInAppEnabled(boolean inAppEnabled) {
        this.inAppEnabled = inAppEnabled;
    }

    public boolean isAnnouncementsEnabled() {
        return announcementsEnabled;
    }

    public void setAnnouncementsEnabled(boolean announcementsEnabled) {
        this.announcementsEnabled = announcementsEnabled;
    }

    public boolean isGradeAlertsEnabled() {
        return gradeAlertsEnabled;
    }

    public void setGradeAlertsEnabled(boolean gradeAlertsEnabled) {
        this.gradeAlertsEnabled = gradeAlertsEnabled;
    }

    public boolean isEmailOptIn() {
        return emailOptIn;
    }

    public void setEmailOptIn(boolean emailOptIn) {
        this.emailOptIn = emailOptIn;
    }

    public boolean isPushOptIn() {
        return pushOptIn;
    }

    public void setPushOptIn(boolean pushOptIn) {
        this.pushOptIn = pushOptIn;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
