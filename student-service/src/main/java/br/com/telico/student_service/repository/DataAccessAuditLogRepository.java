package br.com.telico.student_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.student_service.model.DataAccessAuditLog;

public interface DataAccessAuditLogRepository extends JpaRepository<DataAccessAuditLog, Long> {
    List<DataAccessAuditLog> findTop100ByOrderByOccurredAtDescIdDesc();
    List<DataAccessAuditLog> findByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc(String entityType, Long entityId);
}
