package br.com.telico.grade_service.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "grade_history")
public class GradeHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grade_id", nullable = false)
    private Long gradeId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "activity_id", nullable = false)
    private Long activityId;

    @Column(precision = 6, scale = 2)
    private BigDecimal previousScore;

    @Column(precision = 6, scale = 2)
    private BigDecimal newScore;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private GradeStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GradeStatus newStatus;

    @Column(length = 300)
    private String changeReason;

    @Column(name = "actor_user_id", length = 100)
    private String actorUserId;

    @Column(name = "actor_email", length = 160)
    private String actorEmail;

    @Column(name = "actor_role", length = 30)
    private String actorRole;

    @Column(nullable = false)
    private Instant changedAt = Instant.now();

    public GradeHistory() {
    }

    public GradeHistory(
            Long gradeId,
            Long studentId,
            Long activityId,
            BigDecimal previousScore,
            BigDecimal newScore,
            GradeStatus previousStatus,
            GradeStatus newStatus,
            String changeReason,
            String actorUserId,
            String actorEmail,
            String actorRole,
            Instant changedAt
    ) {
        this.gradeId = gradeId;
        this.studentId = studentId;
        this.activityId = activityId;
        this.previousScore = previousScore;
        this.newScore = newScore;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changeReason = changeReason;
        this.actorUserId = actorUserId;
        this.actorEmail = actorEmail;
        this.actorRole = actorRole;
        this.changedAt = changedAt != null ? changedAt : Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getGradeId() {
        return gradeId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Long getActivityId() {
        return activityId;
    }

    public BigDecimal getPreviousScore() {
        return previousScore;
    }

    public BigDecimal getNewScore() {
        return newScore;
    }

    public GradeStatus getPreviousStatus() {
        return previousStatus;
    }

    public GradeStatus getNewStatus() {
        return newStatus;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public String getActorRole() {
        return actorRole;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
