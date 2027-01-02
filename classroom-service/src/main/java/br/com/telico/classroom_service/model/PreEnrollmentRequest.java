package br.com.telico.classroom_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pre_enrollment_requests")
public class PreEnrollmentRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "protocol_code", nullable = false, unique = true, length = 40)
    private String protocolCode;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "applicant_name", nullable = false, length = 160)
    private String applicantName;

    @Column(name = "preferred_school_code", nullable = false, length = 40)
    private String preferredSchoolCode;

    @Column(name = "secondary_school_code", length = 40)
    private String secondarySchoolCode;

    @Column(name = "desired_grade", nullable = false, length = 80)
    private String desiredGrade;

    @Column(name = "academic_period_id", nullable = false)
    private Long academicPeriodId;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "WAITLISTED";

    @Column(name = "allocated_classroom_id")
    private Long allocatedClassroomId;

    @Column(name = "allocated_enrollment_id")
    private Long allocatedEnrollmentId;

    @Column(name = "requested_by_user_id", length = 100)
    private String requestedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public PreEnrollmentRequest() {}

    public Long getId() { return id; }
    public String getProtocolCode() { return protocolCode; }
    public void setProtocolCode(String protocolCode) { this.protocolCode = protocolCode; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public String getApplicantName() { return applicantName; }
    public void setApplicantName(String applicantName) { this.applicantName = applicantName; }
    public String getPreferredSchoolCode() { return preferredSchoolCode; }
    public void setPreferredSchoolCode(String preferredSchoolCode) { this.preferredSchoolCode = preferredSchoolCode; }
    public String getSecondarySchoolCode() { return secondarySchoolCode; }
    public void setSecondarySchoolCode(String secondarySchoolCode) { this.secondarySchoolCode = secondarySchoolCode; }
    public String getDesiredGrade() { return desiredGrade; }
    public void setDesiredGrade(String desiredGrade) { this.desiredGrade = desiredGrade; }
    public Long getAcademicPeriodId() { return academicPeriodId; }
    public void setAcademicPeriodId(Long academicPeriodId) { this.academicPeriodId = academicPeriodId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getAllocatedClassroomId() { return allocatedClassroomId; }
    public void setAllocatedClassroomId(Long allocatedClassroomId) { this.allocatedClassroomId = allocatedClassroomId; }
    public Long getAllocatedEnrollmentId() { return allocatedEnrollmentId; }
    public void setAllocatedEnrollmentId(Long allocatedEnrollmentId) { this.allocatedEnrollmentId = allocatedEnrollmentId; }
    public String getRequestedByUserId() { return requestedByUserId; }
    public void setRequestedByUserId(String requestedByUserId) { this.requestedByUserId = requestedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
