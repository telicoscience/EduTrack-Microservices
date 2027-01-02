package br.com.telico.student_service.dto;

import java.util.List;

public record CsvImportResultResponse(
        boolean dryRun,
        Long auditLogId,
        int totalRows,
        int validCount,
        int importedCount,
        int duplicateCount,
        int errorCount,
        List<Long> importedStudentIds,
        List<RowDiagnostic> rows
) {
    public record RowDiagnostic(
            int lineNumber,
            String registration,
            String sanitizedName,
            String outcome,
            String message
    ) {}
}
