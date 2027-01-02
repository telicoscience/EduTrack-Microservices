package br.com.telico.grade_service.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse;
import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse.MissingGradeEntry;
import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse.RecoveryEntry;
import br.com.telico.grade_service.dto.ClassroomOperationsReportResponse.StudentPerformanceRow;
import br.com.telico.grade_service.dto.ReportCardResponse;
import br.com.telico.grade_service.dto.ReportCardResponse.SubjectReportEntry;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.security.GradeAccessPolicy;

/**
 * LGPD-minimized CSV (formula-injection escaped) and semantic HTML export engine
 * for individual report cards and classroom operational reports (Sprint 33 — #116).
 */
@Service
public class GradeReportExportService {

    public static final String PRIVACY_NOTICE =
            "LGPD minimized report: excludes student CPF, home addresses, phone numbers, and guardian personal data.";

    private final ReportCardService reportCardService;
    private final GradeRepository gradeRepository;
    private final GradingPolicyService gradingPolicyService;
    private final GradeCalculationEngine calculationEngine;
    private final GradeAccessPolicy accessPolicy;

    public GradeReportExportService(
            ReportCardService reportCardService,
            GradeRepository gradeRepository,
            GradingPolicyService gradingPolicyService,
            GradeCalculationEngine calculationEngine,
            GradeAccessPolicy accessPolicy
    ) {
        this.reportCardService = reportCardService;
        this.gradeRepository = gradeRepository;
        this.gradingPolicyService = gradingPolicyService;
        this.calculationEngine = calculationEngine;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public String exportStudentReportCardCsv(Long studentId, Long academicPeriodId, boolean publishedOnly) {
        ReportCardResponse report = reportCardService.generateReportCard(studentId, academicPeriodId, publishedOnly);
        StringBuilder sb = new StringBuilder();
        sb.append("# EduTrack Individual Report Card — ").append(PRIVACY_NOTICE).append("\n");
        sb.append("student_id,student_name,registration,period_id,subject_id,regular_average,recovery_score,final_average,publication_status,academic_result,policy_version\n");
        for (SubjectReportEntry entry : report.subjects()) {
            sb.append(csvCell(report.studentId())).append(',')
                    .append(csvCell(report.studentName())).append(',')
                    .append(csvCell(report.studentRegistration())).append(',')
                    .append(csvCell(entry.academicPeriodId())).append(',')
                    .append(csvCell(entry.subjectId())).append(',')
                    .append(csvCell(entry.regularAverage())).append(',')
                    .append(csvCell(entry.recoveryScore())).append(',')
                    .append(csvCell(entry.finalAverage())).append(',')
                    .append(csvCell(entry.publicationStatus())).append(',')
                    .append(csvCell(entry.academicResult())).append(',')
                    .append(csvCell(entry.policy() != null ? entry.policy().policyVersion() : null))
                    .append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportStudentReportCardHtml(Long studentId, Long academicPeriodId, boolean publishedOnly) {
        ReportCardResponse report = reportCardService.generateReportCard(studentId, academicPeriodId, publishedOnly);
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">")
                .append("<title>EduTrack Report Card — ").append(escapeHtml(report.studentName())).append("</title>")
                .append("<style>body{font-family:system-ui,sans-serif;color:#132241;margin:24px;}table{border-collapse:collapse;width:100%;}th,td{border:1px solid #cbd5e1;padding:8px;text-align:left;}th{background:#f1f5f9;}</style>")
                .append("</head><body><main>")
                .append("<h1>Boletim Escolar — ").append(escapeHtml(report.studentName())).append("</h1>")
                .append("<p>Matrícula: ").append(escapeHtml(report.studentRegistration()))
                .append(" | Média geral: ").append(escapeHtml(report.overallAverage() != null ? report.overallAverage().toPlainString() : "—")).append("</p>")
                .append("<p><small>").append(escapeHtml(PRIVACY_NOTICE)).append("</small></p>")
                .append("<table><caption>Resumo por disciplina</caption><thead><tr>")
                .append("<th scope=\"col\">Período</th><th scope=\"col\">Disciplina</th><th scope=\"col\">Média</th>")
                .append("<th scope=\"col\">Recuperação</th><th scope=\"col\">Final</th><th scope=\"col\">Situação</th><th scope=\"col\">Política</th>")
                .append("</tr></thead><tbody>");
        for (SubjectReportEntry entry : report.subjects()) {
            sb.append("<tr>")
                    .append("<td>").append(escapeHtml(entry.academicPeriodId())).append("</td>")
                    .append("<td>").append(escapeHtml(entry.subjectId())).append("</td>")
                    .append("<td>").append(escapeHtml(entry.regularAverage())).append("</td>")
                    .append("<td>").append(escapeHtml(entry.recoveryScore())).append("</td>")
                    .append("<td>").append(escapeHtml(entry.finalAverage())).append("</td>")
                    .append("<td>").append(escapeHtml(entry.academicResult())).append("</td>")
                    .append("<td>v").append(escapeHtml(entry.policy() != null ? entry.policy().policyVersion() : 0)).append("</td>")
                    .append("</tr>");
        }
        sb.append("</tbody></table><footer><p><small>Documento para conferência interna — sem valor de histórico oficial assinado.</small></p></footer></main></body></html>");
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public byte[] exportStudentReportCardPdf(
            Long studentId,
            Long academicPeriodId,
            boolean publishedOnly,
            String schoolName,
            String lang
    ) {
        ReportCardResponse report = reportCardService.generateReportCard(studentId, academicPeriodId, publishedOnly);
        List<String> lines = new ArrayList<>();
        lines.add("Student: " + report.studentName() + " | Registration: " + report.studentRegistration());
        lines.add("Overall Average: " + (report.overallAverage() != null ? report.overallAverage().toPlainString() : "-")
                + " | Graded: " + report.totalGradedCount()
                + " | Missing: " + report.totalMissingCount());
        lines.add(PRIVACY_NOTICE);
        lines.add("--------------------------------------------------------------------------------");
        lines.add("Period | Subject | Regular | Recovery | Final | Status | Policy");
        lines.add("--------------------------------------------------------------------------------");
        for (SubjectReportEntry entry : report.subjects()) {
            lines.add(String.format(
                    "P#%s | S#%s | Reg: %s | Rec: %s | Final: %s | %s | v%s",
                    entry.academicPeriodId(),
                    entry.subjectId(),
                    entry.regularAverage() != null ? entry.regularAverage().toPlainString() : "-",
                    entry.recoveryScore() != null ? entry.recoveryScore().toPlainString() : "-",
                    entry.finalAverage() != null ? entry.finalAverage().toPlainString() : "-",
                    entry.academicResult(),
                    entry.policy() != null ? entry.policy().policyVersion() : 0
            ));
        }
        return InstitutionalPdfRenderer.renderDocument(
                "Student Academic Report Card - " + report.studentName(),
                schoolName,
                "Registration " + report.studentRegistration() + (report.publishedOnly() ? " (Published Only)" : ""),
                lang,
                lines
        );
    }

    @Transactional(readOnly = true)
    public ClassroomOperationsReportResponse buildClassroomOperationsReport(Long classroomId, Long academicPeriodId) {
        List<Grade> candidates = accessPolicy.filterAccessibleGrades(
                null,
                gradeRepository.findFiltered(null, null, classroomId, null, academicPeriodId, null)
        );

        Map<String, List<Grade>> grouped = new LinkedHashMap<>();
        Set<Long> evaluatedStudents = new LinkedHashSet<>();
        for (Grade g : candidates) {
            evaluatedStudents.add(g.getStudentId());
            String key = g.getStudentId() + ":" + g.getAcademicPeriodId() + ":" + g.getSubjectId();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(g);
        }

        List<StudentPerformanceRow> performanceRows = new ArrayList<>();
        List<RecoveryEntry> recoveryQueue = new ArrayList<>();
        List<MissingGradeEntry> missingGrades = new ArrayList<>();
        Set<Long> studentsWithMissing = new LinkedHashSet<>();

        for (List<Grade> group : grouped.values()) {
            Grade first = group.get(0);
            GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(first.getAcademicPeriodId());
            SubjectReportEntry entry = calculationEngine.calculateSubjectReport(
                    first.getAcademicPeriodId(),
                    first.getSubjectId(),
                    first.getClassroomId(),
                    group,
                    policy
            );
            performanceRows.add(new StudentPerformanceRow(
                    first.getStudentId(),
                    first.getSubjectId(),
                    entry.finalAverage(),
                    entry.gradedCount(),
                    entry.missingCount(),
                    entry.publicationStatus(),
                    entry.academicResult()
            ));
            if ("RECOVERY_REQUIRED".equals(entry.academicResult()) || "FAILED".equals(entry.academicResult())) {
                recoveryQueue.add(new RecoveryEntry(
                        first.getStudentId(),
                        first.getSubjectId(),
                        entry.finalAverage(),
                        policy.getPassingScore(),
                        entry.academicResult()
                ));
            }
            if (entry.missingCount() > 0 || entry.draftCount() > 0) {
                studentsWithMissing.add(first.getStudentId());
                missingGrades.add(new MissingGradeEntry(
                        first.getStudentId(),
                        first.getSubjectId(),
                        entry.missingCount(),
                        entry.draftCount()
                ));
            }
        }

        return new ClassroomOperationsReportResponse(
                classroomId,
                academicPeriodId,
                Instant.now(),
                PRIVACY_NOTICE,
                evaluatedStudents.size(),
                recoveryQueue.size(),
                studentsWithMissing.size(),
                performanceRows,
                recoveryQueue,
                missingGrades
        );
    }

    @Transactional(readOnly = true)
    public String exportClassroomOperationsCsv(Long classroomId, Long academicPeriodId) {
        ClassroomOperationsReportResponse report = buildClassroomOperationsReport(classroomId, academicPeriodId);
        StringBuilder sb = new StringBuilder();
        sb.append("# EduTrack Classroom Academic & Recovery Report — ").append(PRIVACY_NOTICE).append("\n");
        sb.append("classroom_id,student_id,subject_id,final_average,graded_count,missing_count,publication_status,academic_result\n");
        for (StudentPerformanceRow row : report.performanceRows()) {
            sb.append(csvCell(report.classroomId())).append(',')
                    .append(csvCell(row.studentId())).append(',')
                    .append(csvCell(row.subjectId())).append(',')
                    .append(csvCell(row.finalAverage())).append(',')
                    .append(csvCell(row.gradedCount())).append(',')
                    .append(csvCell(row.missingCount())).append(',')
                    .append(csvCell(row.publicationStatus())).append(',')
                    .append(csvCell(row.academicResult()))
                    .append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportClassroomOperationsHtml(Long classroomId, Long academicPeriodId) {
        ClassroomOperationsReportResponse report = buildClassroomOperationsReport(classroomId, academicPeriodId);
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">")
                .append("<title>EduTrack Classroom Report #").append(classroomId).append("</title>")
                .append("</head><body><main><h1>Relatório Operacional da Turma #").append(classroomId).append("</h1>")
                .append("<p>Estudantes avaliados: ").append(report.totalStudentsEvaluated())
                .append(" | Em recuperação/reprovados: ").append(report.recoveryCount())
                .append(" | Com pendências/rascunhos: ").append(report.missingGradeStudentCount()).append("</p>")
                .append("<p><small>").append(escapeHtml(PRIVACY_NOTICE)).append("</small></p>")
                .append("<table><caption>Desempenho e recuperação</caption><thead><tr>")
                .append("<th scope=\"col\">Estudante ID</th><th scope=\"col\">Disciplina ID</th><th scope=\"col\">Média Final</th><th scope=\"col\">Pendentes</th><th scope=\"col\">Situação</th>")
                .append("</tr></thead><tbody>");
        for (StudentPerformanceRow row : report.performanceRows()) {
            sb.append("<tr><td>").append(escapeHtml(row.studentId())).append("</td><td>")
                    .append(escapeHtml(row.subjectId())).append("</td><td>")
                    .append(escapeHtml(row.finalAverage())).append("</td><td>")
                    .append(escapeHtml(row.missingCount())).append("</td><td>")
                    .append(escapeHtml(row.academicResult())).append("</td></tr>");
        }
        sb.append("</tbody></table></main></body></html>");
        return sb.toString();
    }

    public static String csvCell(Object raw) {
        if (raw == null) {
            return "";
        }
        String text = String.valueOf(raw).replace("\r", " ").replace("\n", " ");
        // Neutralize spreadsheet formula injection (=, +, -, @, tab)
        if (!text.isEmpty()) {
            char first = text.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t') {
                text = "'" + text;
            }
        }
        if (text.contains(",") || text.contains("\"") || text.contains("'")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    public static String escapeHtml(Object raw) {
        if (raw == null) {
            return "—";
        }
        return String.valueOf(raw)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
