package br.com.telico.student_service.model;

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
@Table(name = "guardian_student_relationships")
public class GuardianStudentRelationship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guardian_id", nullable = false)
    private Guardian guardian;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private GuardianRelationshipType relationshipType;

    @Column(nullable = false)
    private Boolean primaryGuardian = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private GuardianAccessScope accessScope = GuardianAccessScope.READ_ONLY_REPORT_CARD;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RelationshipStatus status = RelationshipStatus.ACTIVE;

    @Column(nullable = false)
    private LocalDate startedAt;

    private LocalDate endedAt;

    @Column(length = 300)
    private String revocationReason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "active_relationship_key", unique = true, length = 64)
    private String activeRelationshipKey;

    public static String buildActiveKey(Long guardianId, Long studentId) {
        return guardianId + ":" + studentId;
    }

    public GuardianStudentRelationship() {
    }

    public GuardianStudentRelationship(
            Long id,
            Student student,
            Guardian guardian,
            GuardianRelationshipType relationshipType,
            Boolean primaryGuardian,
            GuardianAccessScope accessScope,
            RelationshipStatus status,
            LocalDate startedAt,
            LocalDate endedAt,
            String revocationReason,
            Instant createdAt
    ) {
        this.id = id;
        this.student = student;
        this.guardian = guardian;
        this.relationshipType = relationshipType;
        this.primaryGuardian = primaryGuardian != null ? primaryGuardian : false;
        this.accessScope = accessScope != null ? accessScope : GuardianAccessScope.READ_ONLY_REPORT_CARD;
        this.status = status != null ? status : RelationshipStatus.ACTIVE;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.revocationReason = revocationReason;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Student getStudent() {
        return student;
    }

    public void setStudent(Student student) {
        this.student = student;
    }

    public Guardian getGuardian() {
        return guardian;
    }

    public void setGuardian(Guardian guardian) {
        this.guardian = guardian;
    }

    public GuardianRelationshipType getRelationshipType() {
        return relationshipType;
    }

    public void setRelationshipType(GuardianRelationshipType relationshipType) {
        this.relationshipType = relationshipType;
    }

    public Boolean getPrimaryGuardian() {
        return primaryGuardian;
    }

    public void setPrimaryGuardian(Boolean primaryGuardian) {
        this.primaryGuardian = primaryGuardian;
    }

    public GuardianAccessScope getAccessScope() {
        return accessScope;
    }

    public void setAccessScope(GuardianAccessScope accessScope) {
        this.accessScope = accessScope;
    }

    public RelationshipStatus getStatus() {
        return status;
    }

    public void setStatus(RelationshipStatus status) {
        this.status = status;
    }

    public LocalDate getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDate startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDate getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(LocalDate endedAt) {
        this.endedAt = endedAt;
    }

    public String getRevocationReason() {
        return revocationReason;
    }

    public void setRevocationReason(String revocationReason) {
        this.revocationReason = revocationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getActiveRelationshipKey() {
        return activeRelationshipKey;
    }

    public void setActiveRelationshipKey(String activeRelationshipKey) {
        this.activeRelationshipKey = activeRelationshipKey;
    }
}
