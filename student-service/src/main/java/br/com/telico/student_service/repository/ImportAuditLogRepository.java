package br.com.telico.student_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.student_service.model.ImportAuditLog;

public interface ImportAuditLogRepository extends JpaRepository<ImportAuditLog, Long> {
    List<ImportAuditLog> findAllByOrderByCreatedAtDescIdDesc();
}
