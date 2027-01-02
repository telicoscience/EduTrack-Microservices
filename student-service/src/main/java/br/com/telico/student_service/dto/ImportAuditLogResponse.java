package br.com.telico.student_service.dto;

import java.time.Instant;

import br.com.telico.student_service.model.ImportAuditLog;

public record ImportAuditLogResponse(
        Long id,
        String importType,
        String actorUserId,
        String actorEmail,
        int totalRows,
        int importedCount,
        int duplicateCount,
        int errorCount,
        boolean dryRun,
        Instant createdAt
) {
    public static ImportAuditLogResponse fromEntity(ImportAuditLog log) {
        return new ImportAuditLogResponse(
                log.getId(),
                log.getImportType(),
                log.getActorUserId(),
                log.getActorEmail(),
                log.getTotalRows(),
                log.getImportedCount(),
                log.getDuplicateCount(),
                log.getErrorCount(),
                log.isDryRun(),
                log.getCreatedAt()
        );
    }
}
