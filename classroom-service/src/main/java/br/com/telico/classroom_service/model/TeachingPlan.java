package br.com.telico.classroom_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "teaching_plans")
public class TeachingPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "grade_level", nullable = false, length = 60)
    private String gradeLevel;

    @Column(name = "estimated_periods", nullable = false)
    private Integer estimatedPeriods = 2;

    @Column(length = 1000)
    private String objectives;

    @Column(name = "content_outline", nullable = false, length = 2000)
    private String contentOutline;

    @Column(length = 500)
    private String methodology;

    @Column(length = 500)
    private String resources;

    @Column(length = 500)
    private String homework;

    @Column(name = "bncc_codes", length = 300)
    private String bnccCodes;

    @Column(name = "owner_teacher_id")
    private Long ownerTeacherId;

    @Column(name = "shared_with_school", nullable = false)
    private boolean sharedWithSchool = false;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_by_email", length = 160)
    private String createdByEmail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public TeachingPlan() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Subject getSubject() {
        return subject;
    }

    public void setSubject(Subject subject) {
        this.subject = subject;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(String gradeLevel) {
        this.gradeLevel = gradeLevel;
    }

    public Integer getEstimatedPeriods() {
        return estimatedPeriods;
    }

    public void setEstimatedPeriods(Integer estimatedPeriods) {
        this.estimatedPeriods = estimatedPeriods;
    }

    public String getObjectives() {
        return objectives;
    }

    public void setObjectives(String objectives) {
        this.objectives = objectives;
    }

    public String getContentOutline() {
        return contentOutline;
    }

    public void setContentOutline(String contentOutline) {
        this.contentOutline = contentOutline;
    }

    public String getMethodology() {
        return methodology;
    }

    public void setMethodology(String methodology) {
        this.methodology = methodology;
    }

    public String getResources() {
        return resources;
    }

    public void setResources(String resources) {
        this.resources = resources;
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

    public Long getOwnerTeacherId() {
        return ownerTeacherId;
    }

    public void setOwnerTeacherId(Long ownerTeacherId) {
        this.ownerTeacherId = ownerTeacherId;
    }

    public boolean isSharedWithSchool() {
        return sharedWithSchool;
    }

    public void setSharedWithSchool(boolean sharedWithSchool) {
        this.sharedWithSchool = sharedWithSchool;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCreatedByEmail() {
        return createdByEmail;
    }

    public void setCreatedByEmail(String createdByEmail) {
        this.createdByEmail = createdByEmail;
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
