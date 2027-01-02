package br.com.telico.classroom_service.model;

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
@Table(name = "early_childhood_descriptive_reports")
public class EarlyChildhoodDescriptiveReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "classroom_id", nullable = false)
    private Long classroomId;

    @Column(name = "academic_period_id", nullable = false)
    private Long academicPeriodId;

    @Enumerated(EnumType.STRING)
    @Column(name = "bncc_field_of_experience", nullable = false, length = 70)
    private BnccFieldOfExperience bnccFieldOfExperience;

    @Column(name = "narrative_text", nullable = false, length = 2000)
    private String narrativeText;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(name = "authored_by_email", length = 160)
    private String authoredByEmail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "published_at")
    private Instant publishedAt;

    public EarlyChildhoodDescriptiveReport() {}

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getClassroomId() { return classroomId; }
    public void setClassroomId(Long classroomId) { this.classroomId = classroomId; }
    public Long getAcademicPeriodId() { return academicPeriodId; }
    public void setAcademicPeriodId(Long academicPeriodId) { this.academicPeriodId = academicPeriodId; }
    public BnccFieldOfExperience getBnccFieldOfExperience() { return bnccFieldOfExperience; }
    public void setBnccFieldOfExperience(BnccFieldOfExperience bnccFieldOfExperience) { this.bnccFieldOfExperience = bnccFieldOfExperience; }
    public String getNarrativeText() { return narrativeText; }
    public void setNarrativeText(String narrativeText) { this.narrativeText = narrativeText; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAuthoredByEmail() { return authoredByEmail; }
    public void setAuthoredByEmail(String authoredByEmail) { this.authoredByEmail = authoredByEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
}
