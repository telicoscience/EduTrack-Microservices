package br.com.telico.grade_service.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse;
import br.com.telico.grade_service.dto.YearlyConsolidationResponse;
import br.com.telico.grade_service.dto.YearlyConsolidationResponse.PeriodSnapshot;
import br.com.telico.grade_service.dto.YearlyConsolidationResponse.YearlySubjectConsolidation;
import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;
import br.com.telico.grade_service.model.IssuedSchoolDocument;
import br.com.telico.grade_service.repository.IssuedSchoolDocumentRepository;
import br.com.telico.grade_service.security.AuthenticatedUser;
import br.com.telico.grade_service.security.GradeAccessPolicy;

/**
 * Issues institutional transcripts, declarations, and final results minutes in tagged
 * PDF/UA-1 structural PDFs backed by tamper-evident verification codes (Epic #138 / Issue #143).
 */
@Service
public class SchoolDocumentService {

    public static final Set<String> SUPPORTED_TYPES = Set.of(
            "TRANSCRIPT",
            "ENROLLMENT_DECLARATION",
            "ATTENDANCE_DECLARATION",
            "TRANSFER_DECLARATION",
            "COMPLETION_DECLARATION",
            "FINAL_MINUTES"
    );

    public record IssueDocumentRequest(
            String documentType,
            Long studentId,
            Long classroomId,
            String schoolName,
            String lang
    ) {}

    public record IssuedDocumentResponse(
            Long id,
            String verificationCode,
            String documentType,
            Long studentId,
            Long classroomId,
            String schoolName,
            String templateVersion,
            String contentSha256,
            Instant issuedAt
    ) {}

    public record DocumentVerificationResponse(
            boolean valid,
            String verificationCode,
            String documentType,
            String schoolName,
            String templateVersion,
            String contentSha256Prefix,
            Instant issuedAt,
            String privacyNotice
    ) {}

    private final IssuedSchoolDocumentRepository documentRepository;
    private final ReportCardService reportCardService;
    private final GradeReportExportService reportExportService;
    private final GradeAccessPolicy accessPolicy;

    public SchoolDocumentService(
            IssuedSchoolDocumentRepository documentRepository,
            ReportCardService reportCardService,
            GradeReportExportService reportExportService,
            GradeAccessPolicy accessPolicy
    ) {
        this.documentRepository = documentRepository;
        this.reportCardService = reportCardService;
        this.reportExportService = reportExportService;
        this.accessPolicy = accessPolicy;
    }

    @Transactional
    public IssuedDocumentResponse issueDocument(IssueDocumentRequest request) {
        if (request == null || request.documentType() == null || request.documentType().isBlank()) {
            throw new BusinessRuleException("documentType is required");
        }
        String type = request.documentType().trim().toUpperCase();
        if (!SUPPORTED_TYPES.contains(type)) {
            throw new BusinessRuleException("Unsupported documentType: " + type + " (supported: " + SUPPORTED_TYPES + ")");
        }
        if ("FINAL_MINUTES".equals(type) && request.classroomId() == null) {
            throw new BusinessRuleException("classroomId is required for FINAL_MINUTES");
        }
        if (!"FINAL_MINUTES".equals(type) && request.studentId() == null) {
            throw new BusinessRuleException("studentId is required for " + type);
        }

        String schoolName = (request.schoolName() == null || request.schoolName().isBlank())
                ? "EduTrack Institutional School"
                : request.schoolName().trim();

        String verificationCode = "EDT-" + Year.now().getValue() + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        List<String> lines = buildDocumentBody(type, request.studentId(), request.classroomId(), verificationCode);
        String digest = sha256Hex(String.join("\n", lines));

        AuthenticatedUser caller = accessPolicy.currentUser();
        IssuedSchoolDocument doc = new IssuedSchoolDocument();
        doc.setVerificationCode(verificationCode);
        doc.setDocumentType(type);
        doc.setStudentId(request.studentId());
        doc.setClassroomId(request.classroomId());
        doc.setSchoolName(schoolName);
        doc.setTemplateVersion(InstitutionalPdfRenderer.TEMPLATE_VERSION);
        doc.setContentSha256(digest);
        doc.setIssuedByEmail(caller != null ? caller.email() : "system");
        doc.setIssuedAt(Instant.now());

        IssuedSchoolDocument saved = documentRepository.saveAndFlush(doc);
        return new IssuedDocumentResponse(
                saved.getId(),
                saved.getVerificationCode(),
                saved.getDocumentType(),
                saved.getStudentId(),
                saved.getClassroomId(),
                saved.getSchoolName(),
                saved.getTemplateVersion(),
                saved.getContentSha256(),
                saved.getIssuedAt()
        );
    }

    @Transactional(readOnly = true)
    public byte[] renderDocumentPdf(String verificationCode, String lang) {
        IssuedSchoolDocument doc = documentRepository.findByVerificationCode(verificationCode.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("IssuedSchoolDocument", 0L));
        if (doc.getStudentId() != null) {
            accessPolicy.assertCanReadStudentAcademicData(doc.getStudentId());
        }
        List<String> lines = buildDocumentBody(doc.getDocumentType(), doc.getStudentId(), doc.getClassroomId(), doc.getVerificationCode());
        return InstitutionalPdfRenderer.renderDocument(
                formatDocumentTitle(doc.getDocumentType()),
                doc.getSchoolName(),
                "Verification Code: " + doc.getVerificationCode() + " | SHA-256: " + doc.getContentSha256().substring(0, 12),
                lang,
                lines
        );
    }

    @Transactional(readOnly = true)
    public DocumentVerificationResponse verifyCode(String verificationCode) {
        IssuedSchoolDocument doc = documentRepository.findByVerificationCode(verificationCode.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("IssuedSchoolDocument", 0L));
        return new DocumentVerificationResponse(
                true,
                doc.getVerificationCode(),
                doc.getDocumentType(),
                doc.getSchoolName(),
                doc.getTemplateVersion(),
                doc.getContentSha256().substring(0, 16),
                doc.getIssuedAt(),
                "LGPD minimized verification: authenticates issuance metadata without exposing student PII or grades."
        );
    }

    private List<String> buildDocumentBody(String type, Long studentId, Long classroomId, String code) {
        List<String> lines = new ArrayList<>();
        lines.add("Document Type: " + formatDocumentTitle(type));
        lines.add("Verification Code: " + code);
        lines.add("LGPD Minimized: Excludes CPF, home address, and unpublished DRAFT grades.");
        lines.add("--------------------------------------------------------------------------------");

        if ("FINAL_MINUTES".equals(type)) {
            ClassroomOperationsReportResponse ops = reportExportService.buildClassroomOperationsReport(classroomId, null);
            lines.add("Classroom #" + classroomId + " | Evaluated Students: " + ops.totalStudentsEvaluated()
                    + " | Recovery/Failed: " + ops.recoveryCount());
            for (ClassroomOperationsReportResponse.StudentPerformanceRow row : ops.performanceRows()) {
                // Strictly include only FINAL (100% published) rows — never leak DRAFT/PROVISIONAL grades into Final Minutes
                if ("FINAL".equals(row.publicationStatus())) {
                    lines.add("Student #" + row.studentId() + " | Subject #" + row.subjectId()
                            + " | Final Avg: " + (row.finalAverage() != null ? row.finalAverage().toPlainString() : "-")
                            + " | Result: " + row.academicResult());
                }
            }
            return lines;
        }

        // Strictly publishedOnly=true so DRAFT grades never leak into official-format documents
        YearlyConsolidationResponse yearly = reportCardService.generateYearlyConsolidation(studentId, null, true);
        lines.add("Student: " + yearly.studentName() + " | Registration: " + yearly.studentRegistration());
        if (yearly.transferDetected()) {
            lines.add("Mid-year Classroom Transfer Preserved (Classrooms: " + yearly.distinctClassroomIds() + ")");
        }
        lines.add("--------------------------------------------------------------------------------");
        for (YearlySubjectConsolidation subj : yearly.subjects()) {
            lines.add("Subject #" + subj.subjectId() + " | Annual Status: " + subj.annualStatus()
                    + " | Consolidated Avg: " + (subj.consolidatedAverage() != null ? subj.consolidatedAverage().toPlainString() : "Pending"));
            for (PeriodSnapshot p : subj.periods()) {
                lines.add("  Period #" + p.academicPeriodId() + " (Class #" + p.classroomId()
                        + ", Policy v" + (p.policy() != null ? p.policy().policyVersion() : 0) + "): Final="
                        + (p.finalAverage() != null ? p.finalAverage().toPlainString() : "-")
                        + " [" + p.academicResult() + "]");
            }
        }
        return lines;
    }

    private String formatDocumentTitle(String type) {
        return switch (type) {
            case "TRANSCRIPT" -> "Historico Escolar (Academic Transcript)";
            case "ENROLLMENT_DECLARATION" -> "Declaracao de Matricula (Enrollment Declaration)";
            case "ATTENDANCE_DECLARATION" -> "Declaracao de Frequencia (Attendance Declaration)";
            case "TRANSFER_DECLARATION" -> "Declaracao de Transferencia (Transfer Declaration)";
            case "COMPLETION_DECLARATION" -> "Declaracao de Conclusao (Completion Declaration)";
            case "FINAL_MINUTES" -> "Ata de Resultados Finais (Final Results Minutes)";
            default -> type;
        };
    }

    private String sha256Hex(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
