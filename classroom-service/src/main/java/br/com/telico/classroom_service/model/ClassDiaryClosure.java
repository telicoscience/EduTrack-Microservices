package br.com.telico.classroom_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "class_diary_closures")
public class ClassDiaryClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teaching_assignment_id", nullable = false, unique = true)
    private TeachingAssignment teachingAssignment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DiaryClosureStatus status = DiaryClosureStatus.OPEN;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "submitted_by_email", length = 160)
    private String submittedByEmail;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by_email", length = 160)
    private String closedByEmail;

    @Column(name = "closure_notes", length = 500)
    private String closureNotes;

    @Column(name = "reopened_at")
    private Instant reopenedAt;

    @Column(name = "reopened_by_email", length = 160)
    private String reopenedByEmail;

    @Column(name = "reopen_reason", length = 500)
    private String reopenReason;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ClassDiaryClosure() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public TeachingAssignment getTeachingAssignment() {
        return teachingAssignment;
    }

    public void setTeachingAssignment(TeachingAssignment teachingAssignment) {
        this.teachingAssignment = teachingAssignment;
    }

    public DiaryClosureStatus getStatus() {
        return status;
    }

    public void setStatus(DiaryClosureStatus status) {
        this.status = status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public String getSubmittedByEmail() {
        return submittedByEmail;
    }

    public void setSubmittedByEmail(String submittedByEmail) {
        this.submittedByEmail = submittedByEmail;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(Instant closedAt) {
        this.closedAt = closedAt;
    }

    public String getClosedByEmail() {
        return closedByEmail;
    }

    public void setClosedByEmail(String closedByEmail) {
        this.closedByEmail = closedByEmail;
    }

    public String getClosureNotes() {
        return closureNotes;
    }

    public void setClosureNotes(String closureNotes) {
        this.closureNotes = closureNotes;
    }

    public Instant getReopenedAt() {
        return reopenedAt;
    }

    public void setReopenedAt(Instant reopenedAt) {
        this.reopenedAt = reopenedAt;
    }

    public String getReopenedByEmail() {
        return reopenedByEmail;
    }

    public void setReopenedByEmail(String reopenedByEmail) {
        this.reopenedByEmail = reopenedByEmail;
    }

    public String getReopenReason() {
        return reopenReason;
    }

    public void setReopenReason(String reopenReason) {
        this.reopenReason = reopenReason;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
