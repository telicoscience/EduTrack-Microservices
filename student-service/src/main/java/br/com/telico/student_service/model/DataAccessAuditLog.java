package br.com.telico.student_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "data_access_audit_logs")
public class DataAccessAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "actor_user_id", length = 100)
    private String actorUserId;

    @Column(name = "actor_email", length = 160)
    private String actorEmail;

    @Column(name = "details", length = 300)
    private String details;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public DataAccessAuditLog() {
    }

    public DataAccessAuditLog(
            String entityType,
            Long entityId,
            String action,
            String actorUserId,
            String actorEmail,
            String details,
            Instant occurredAt
    ) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.action = action;
        this.actorUserId = actorUserId;
        this.actorEmail = actorEmail;
        this.details = details;
        this.occurredAt = occurredAt;
    }

    public Long getId() {
        return id;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public String getAction() {
        return action;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public String getDetails() {
        return details;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
