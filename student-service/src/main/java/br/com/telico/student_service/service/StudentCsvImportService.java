package br.com.telico.student_service.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.student_service.dto.CsvImportRequest;
import br.com.telico.student_service.dto.CsvImportResultResponse;
import br.com.telico.student_service.dto.CsvImportResultResponse.RowDiagnostic;
import br.com.telico.student_service.dto.ImportAuditLogResponse;
import br.com.telico.student_service.exception.BusinessRuleException;
import br.com.telico.student_service.model.ImportAuditLog;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.ImportAuditLogRepository;
import br.com.telico.student_service.repository.StudentRepository;
import br.com.telico.student_service.security.AuthenticatedUser;

/**
 * Preview-first, transactional CSV student import and LGPD-minimized CSV roster export
 * with spreadsheet formula-injection neutralization and immutable audit history (Sprint 33 — #118).
 */
@Service
public class StudentCsvImportService {

    public static final int MAX_PAYLOAD_BYTES = 512 * 1024;
    public static final int MAX_ROWS = 500;
    public static final String EXPORT_PRIVACY_NOTICE =
            "LGPD minimized roster export: excludes CPF, addresses, phone numbers, and guardian credentials.";

    private final StudentRepository studentRepository;
    private final ImportAuditLogRepository auditLogRepository;

    public StudentCsvImportService(
            StudentRepository studentRepository,
            ImportAuditLogRepository auditLogRepository
    ) {
        this.studentRepository = studentRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public CsvImportResultResponse preview(CsvImportRequest request) {
        ParsedBatch batch = parseAndValidate(request.csvContent());
        return new CsvImportResultResponse(
                true,
                null,
                batch.totalRows,
                batch.validStudents.size(),
                0,
                batch.duplicateCount,
                batch.errorCount,
                List.of(),
                batch.diagnostics
        );
    }

    @Transactional
    public CsvImportResultResponse apply(CsvImportRequest request, AuthenticatedUser actor) {
        ParsedBatch batch = parseAndValidate(request.csvContent());
        if (batch.errorCount > 0) {
            throw new BusinessRuleException(
                    "CSV import aborted: " + batch.errorCount + " row(s) failed validation. Run /students/import/preview to inspect errors."
            );
        }
        if (batch.duplicateCount > 0 && !request.shouldSkipDuplicates()) {
            throw new BusinessRuleException(
                    "CSV import aborted: " + batch.duplicateCount + " duplicate registration(s) detected. Resolve duplicates or set skipDuplicates=true."
            );
        }

        List<Long> importedIds = new ArrayList<>();
        for (Student student : batch.validStudents) {
            Student saved = studentRepository.save(student);
            importedIds.add(saved.getId());
        }

        ImportAuditLog savedLog = auditLogRepository.save(new ImportAuditLog(
                "STUDENTS_CSV",
                actor != null ? actor.userId() : null,
                actor != null ? actor.email() : null,
                batch.totalRows,
                importedIds.size(),
                batch.duplicateCount,
                batch.errorCount,
                false,
                Instant.now()
        ));

        return new CsvImportResultResponse(
                false,
                savedLog.getId(),
                batch.totalRows,
                batch.validStudents.size(),
                importedIds.size(),
                batch.duplicateCount,
                batch.errorCount,
                importedIds,
                batch.diagnostics
        );
    }

    @Transactional(readOnly = true)
    public List<ImportAuditLogResponse> listAuditLogs() {
        return auditLogRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(ImportAuditLogResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportMinimizedRosterCsv() {
        List<Student> students = studentRepository.findAll();
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("# EduTrack Student Roster - ").append(EXPORT_PRIVACY_NOTICE).append("\n");
        sb.append("id,name,registration,grade,class_group,shift,status\n");
        for (Student s : students) {
            sb.append(csvCell(s.getId())).append(',')
                    .append(csvCell(s.getName())).append(',')
                    .append(csvCell(s.getRegistration())).append(',')
                    .append(csvCell(s.getGrade())).append(',')
                    .append(csvCell(s.getClassGroup())).append(',')
                    .append(csvCell(s.getShift())).append(',')
                    .append(csvCell(s.getStatus()))
                    .append('\n');
        }
        return sb.toString();
    }

    private ParsedBatch parseAndValidate(String rawCsv) {
        if (rawCsv == null || rawCsv.isBlank()) {
            throw new BusinessRuleException("CSV payload must not be empty");
        }
        byte[] bytes = rawCsv.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_PAYLOAD_BYTES) {
            throw new BusinessRuleException("CSV payload exceeds maximum allowed size of " + MAX_PAYLOAD_BYTES + " bytes");
        }

        String normalized = rawCsv.replace("\uFEFF", "").replace("\r\n", "\n").replace("\r", "\n");
        String[] rawLines = normalized.split("\n");
        List<String> nonEmptyLines = new ArrayList<>();
        for (String line : rawLines) {
            if (!line.trim().isEmpty()) {
                nonEmptyLines.add(line);
            }
        }
        if (nonEmptyLines.size() < 2) {
            throw new BusinessRuleException("CSV must include a header row and at least one student row");
        }

        String headerLine = nonEmptyLines.get(0);
        char delimiter = detectDelimiter(headerLine);
        List<String> headers = parseCsvLine(headerLine, delimiter);
        Map<String, Integer> colIndex = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            colIndex.put(headers.get(i).trim().toLowerCase(Locale.ROOT), i);
        }

        if (!colIndex.containsKey("name") || !colIndex.containsKey("registration")) {
            throw new BusinessRuleException("Malformed CSV header: required columns are 'name' and 'registration'");
        }

        int dataRows = nonEmptyLines.size() - 1;
        if (dataRows > MAX_ROWS) {
            throw new BusinessRuleException("CSV exceeds maximum allowed row count of " + MAX_ROWS);
        }

        List<Student> validStudents = new ArrayList<>();
        List<RowDiagnostic> diagnostics = new ArrayList<>();
        Set<String> seenRegistrations = new HashSet<>();
        int duplicateCount = 0;
        int errorCount = 0;

        for (int i = 1; i < nonEmptyLines.size(); i++) {
            int lineNum = i + 1;
            List<String> cols = parseCsvLine(nonEmptyLines.get(i), delimiter);
            String rawName = readCol(cols, colIndex.get("name"));
            String rawRegistration = readCol(cols, colIndex.get("registration"));
            String grade = sanitizeImportedCell(readCol(cols, colIndex.get("grade")));
            String classGroup = sanitizeImportedCell(readCol(cols, colIndex.get("class_group")));
            String shift = sanitizeImportedCell(readCol(cols, colIndex.get("shift")));
            String status = sanitizeImportedCell(readCol(cols, colIndex.get("status")));
            String guardianName = sanitizeImportedCell(readCol(cols, colIndex.get("guardian_name")));

            String name = sanitizeImportedCell(rawName);
            String registration = sanitizeImportedCell(rawRegistration);

            if (name.isBlank()) {
                errorCount++;
                diagnostics.add(new RowDiagnostic(lineNum, registration, name, "ERROR", "Student name is required"));
                continue;
            }
            if (registration.isBlank()) {
                errorCount++;
                diagnostics.add(new RowDiagnostic(lineNum, registration, name, "ERROR", "Student registration is required"));
                continue;
            }
            if (name.length() > 150 || registration.length() > 64) {
                errorCount++;
                diagnostics.add(new RowDiagnostic(lineNum, registration, name, "ERROR", "Name or registration exceeds maximum length"));
                continue;
            }

            String regKey = registration.toLowerCase(Locale.ROOT);
            if (!seenRegistrations.add(regKey)) {
                duplicateCount++;
                diagnostics.add(new RowDiagnostic(lineNum, registration, name, "DUPLICATE", "Duplicate registration within uploaded CSV"));
                continue;
            }
            if (studentRepository.existsByRegistrationIgnoreCase(registration)) {
                duplicateCount++;
                diagnostics.add(new RowDiagnostic(lineNum, registration, name, "DUPLICATE", "Registration already exists in student-service"));
                continue;
            }

            Student student = new Student();
            student.setName(name);
            student.setRegistration(registration);
            student.setGrade(grade.isBlank() ? null : grade);
            student.setClassGroup(classGroup.isBlank() ? null : classGroup);
            student.setShift(shift.isBlank() ? "Morning" : shift);
            student.setStatus(status.isBlank() ? "Active" : status);
            student.setGuardianName(guardianName.isBlank() ? null : guardianName);
            validStudents.add(student);
            diagnostics.add(new RowDiagnostic(lineNum, registration, name, "VALID", "Ready to import"));
        }

        return new ParsedBatch(dataRows, validStudents, duplicateCount, errorCount, diagnostics);
    }

    private char detectDelimiter(String headerLine) {
        int commas = 0;
        int semicolons = 0;
        for (int i = 0; i < headerLine.length(); i++) {
            char c = headerLine.charAt(i);
            if (c == ',') commas++;
            else if (c == ';') semicolons++;
        }
        return semicolons > commas ? ';' : ',';
    }

    private List<String> parseCsvLine(String line, char delimiter) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == delimiter && !inQuotes) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields;
    }

    private String readCol(List<String> cols, Integer idx) {
        if (idx == null || idx < 0 || idx >= cols.size()) {
            return "";
        }
        return cols.get(idx).trim();
    }

    public static String sanitizeImportedCell(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        // Neutralize leading spreadsheet formula triggers (=, +, -, @, tab)
        while (!trimmed.isEmpty() && "=+-@\t".indexOf(trimmed.charAt(0)) >= 0) {
            trimmed = trimmed.substring(1).trim();
        }
        return trimmed;
    }

    public static String csvCell(Object raw) {
        if (raw == null) {
            return "";
        }
        String text = String.valueOf(raw).replace("\r", " ").replace("\n", " ");
        if (!text.isEmpty() && "=+-@\t".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        if (text.contains(",") || text.contains("\"") || text.contains("'")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private record ParsedBatch(
            int totalRows,
            List<Student> validStudents,
            int duplicateCount,
            int errorCount,
            List<RowDiagnostic> diagnostics
    ) {}
}
