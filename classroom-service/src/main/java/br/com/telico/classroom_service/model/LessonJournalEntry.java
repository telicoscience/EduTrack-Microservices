package br.com.telico.classroom_service.model;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "lesson_journal_entries")
public class LessonJournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teaching_assignment_id", nullable = false)
    private TeachingAssignment teachingAssignment;

    @Column(name = "lesson_date", nullable = false)
    private LocalDate lessonDate;

    @Column(name = "teaching_periods", nullable = false)
    private Integer teachingPeriods = 1;

    @Column(nullable = false, length = 160)
    private String topic;

    @Column(name = "content_summary", nullable = false, length = 2000)
    private String contentSummary;

    @Column(length = 500)
    private String methodology;

    @Column(length = 500)
    private String homework;

    @Column(name = "bncc_codes", length = 200)
    private String bnccCodes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LessonJournalStatus status = LessonJournalStatus.DRAFT;

    @Column(name = "active_scope_key", unique = true, length = 80)
    private String activeScopeKey;

    @Column(name = "copied_from_entry_id")
    private Long copiedFromEntryId;

    @Column(name = "recorded_by_user_id", length = 64)
    private String recordedByUserId;

    @Column(name = "recorded_by_email", length = 160)
    private String recordedByEmail;

    @Column(name = "recorded_by_role", length = 32)
    private String recordedByRole;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static String buildActiveScopeKey(Long assignmentId, LocalDate lessonDate) {
        return assignmentId + ":" + lessonDate;
    }

    public LessonJournalEntry() {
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

    public LocalDate getLessonDate() {
        return lessonDate;
    }

    public void setLessonDate(LocalDate lessonDate) {
        this.lessonDate = lessonDate;
    }

    public Integer getTeachingPeriods() {
        return teachingPeriods;
    }

    public void setTeachingPeriods(Integer teachingPeriods) {
        this.teachingPeriods = teachingPeriods;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getContentSummary() {
        return contentSummary;
    }

    public void setContentSummary(String contentSummary) {
        this.contentSummary = contentSummary;
    }

    public String getMethodology() {
        return methodology;
    }

    public void setMethodology(String methodology) {
        this.methodology = methodology;
    }

    public String getHomework() {
        return homework;
    }

    public void setHomework(String homework) {
        this.homework = homework;
    }

    public String getBnccCodes() {
        return bnccCodes;
    }

    public void setBnccCodes(String bnccCodes) {
        this.bnccCodes = bnccCodes;
    }

    public LessonJournalStatus getStatus() {
        return status;
    }

    public void setStatus(LessonJournalStatus status) {
        this.status = status;
    }

    public String getActiveScopeKey() {
        return activeScopeKey;
    }

    public void setActiveScopeKey(String activeScopeKey) {
        this.activeScopeKey = activeScopeKey;
    }

    public Long getCopiedFromEntryId() {
        return copiedFromEntryId;
    }

    public void setCopiedFromEntryId(Long copiedFromEntryId) {
        this.copiedFromEntryId = copiedFromEntryId;
    }

    public String getRecordedByUserId() {
        return recordedByUserId;
    }

    public void setRecordedByUserId(String recordedByUserId) {
        this.recordedByUserId = recordedByUserId;
    }

    public String getRecordedByEmail() {
        return recordedByEmail;
    }

    public void setRecordedByEmail(String recordedByEmail) {
        this.recordedByEmail = recordedByEmail;
    }

    public String getRecordedByRole() {
        return recordedByRole;
    }

    public void setRecordedByRole(String recordedByRole) {
        this.recordedByRole = recordedByRole;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
