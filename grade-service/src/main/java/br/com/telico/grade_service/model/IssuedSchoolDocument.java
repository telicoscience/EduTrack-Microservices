package br.com.telico.grade_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "issued_school_documents")
public class IssuedSchoolDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "verification_code", nullable = false, unique = true, length = 40)
    private String verificationCode;

    @Column(name = "document_type", nullable = false, length = 40)
    private String documentType;

    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "classroom_id")
    private Long classroomId;

    @Column(name = "school_name", nullable = false, length = 160)
    private String schoolName;

    @Column(name = "template_version", nullable = false, length = 40)
    private String templateVersion;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "issued_by_email", length = 160)
    private String issuedByEmail;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    public IssuedSchoolDocument() {}

    public Long getId() { return id; }
    public String getVerificationCode() { return verificationCode; }
    public void setVerificationCode(String verificationCode) { this.verificationCode = verificationCode; }
    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getClassroomId() { return classroomId; }
    public void setClassroomId(Long classroomId) { this.classroomId = classroomId; }
    public String getSchoolName() { return schoolName; }
    public void setSchoolName(String schoolName) { this.schoolName = schoolName; }
    public String getTemplateVersion() { return templateVersion; }
    public void setTemplateVersion(String templateVersion) { this.templateVersion = templateVersion; }
    public String getContentSha256() { return contentSha256; }
    public void setContentSha256(String contentSha256) { this.contentSha256 = contentSha256; }
    public String getIssuedByEmail() { return issuedByEmail; }
    public void setIssuedByEmail(String issuedByEmail) { this.issuedByEmail = issuedByEmail; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant issuedAt) { this.issuedAt = issuedAt; }
}
