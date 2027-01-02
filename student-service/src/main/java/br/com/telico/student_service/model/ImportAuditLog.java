package br.com.telico.student_service.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "import_audit_logs")
public class ImportAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "import_type", nullable = false, length = 40)
    private String importType;

    @Column(name = "actor_user_id", length = 100)
    private String actorUserId;

    @Column(name = "actor_email", length = 160)
    private String actorEmail;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "imported_count", nullable = false)
    private int importedCount;

    @Column(name = "duplicate_count", nullable = false)
    private int duplicateCount;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    @Column(name = "dry_run", nullable = false)
    private boolean dryRun;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ImportAuditLog() {
    }

    public ImportAuditLog(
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
        this.importType = importType;
        this.actorUserId = actorUserId;
        this.actorEmail = actorEmail;
        this.totalRows = totalRows;
        this.importedCount = importedCount;
        this.duplicateCount = duplicateCount;
        this.errorCount = errorCount;
        this.dryRun = dryRun;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getImportType() {
        return importType;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getImportedCount() {
        return importedCount;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
