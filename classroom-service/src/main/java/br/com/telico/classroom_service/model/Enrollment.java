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
@Table(name = "enrollments")
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "academic_period_id", nullable = false)
    private AcademicPeriod academicPeriod;

    @Column(nullable = false)
    private LocalDate enrollmentDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EnrollmentStatus status = EnrollmentStatus.ACTIVE;

    @Column(nullable = false)
    private Instant statusChangedAt;

    @Column(length = 300)
    private String statusReason;

    @Column(name = "active_student_period_key", unique = true, length = 64)
    private String activeStudentPeriodKey;

    public static String buildActiveKey(Long studentId, Long academicPeriodId) {
        return studentId + ":" + academicPeriodId;
    }

    public Enrollment() {
    }

    public Enrollment(
            Long id,
            Long studentId,
            Classroom classroom,
            AcademicPeriod academicPeriod,
            LocalDate enrollmentDate,
            EnrollmentStatus status,
            Instant statusChangedAt,
            String statusReason
    ) {
        this.id = id;
        this.studentId = studentId;
        this.classroom = classroom;
        this.academicPeriod = academicPeriod;
        this.enrollmentDate = enrollmentDate;
        this.status = status != null ? status : EnrollmentStatus.ACTIVE;
        this.statusChangedAt = statusChangedAt;
        this.statusReason = statusReason;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public void setClassroom(Classroom classroom) {
        this.classroom = classroom;
    }

    public AcademicPeriod getAcademicPeriod() {
        return academicPeriod;
    }

    public void setAcademicPeriod(AcademicPeriod academicPeriod) {
        this.academicPeriod = academicPeriod;
    }

    public LocalDate getEnrollmentDate() {
        return enrollmentDate;
    }

    public void setEnrollmentDate(LocalDate enrollmentDate) {
        this.enrollmentDate = enrollmentDate;
    }

    public EnrollmentStatus getStatus() {
        return status;
    }

    public void setStatus(EnrollmentStatus status) {
        this.status = status;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }

    public void setStatusChangedAt(Instant statusChangedAt) {
        this.statusChangedAt = statusChangedAt;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public void setStatusReason(String statusReason) {
        this.statusReason = statusReason;
    }

    public String getActiveStudentPeriodKey() {
        return activeStudentPeriodKey;
    }

    public void setActiveStudentPeriodKey(String activeStudentPeriodKey) {
        this.activeStudentPeriodKey = activeStudentPeriodKey;
    }
}
