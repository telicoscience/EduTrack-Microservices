package br.com.telico.grade_service.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.OutboxEvent;
import br.com.telico.grade_service.model.OutboxEventStatus;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(
            OutboxEventStatus status,
            Instant now,
            Pageable pageable
    );

    long deleteByStatusAndPublishedAtBefore(OutboxEventStatus status, Instant cutoff);

    long countByStatus(OutboxEventStatus status);
}
