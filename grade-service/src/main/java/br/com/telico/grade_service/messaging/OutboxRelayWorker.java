package br.com.telico.grade_service.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import br.com.telico.grade_service.model.OutboxEvent;
import br.com.telico.grade_service.model.OutboxEventStatus;
import br.com.telico.grade_service.repository.OutboxEventRepository;

/**
 * Polling Transactional Outbox relay worker (ADR 0006, Issue #89).
 * Publishes pending domain events from PostgreSQL to RabbitMQ with exponential backoff
 * and prunes old published entries to bound table growth.
 */
@Component
public class OutboxRelayWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayWorker.class);

    private final OutboxEventRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final String exchange;
    private final boolean messagingEnabled;
    private final boolean relayEnabled;
    private final int batchSize;
    private final int maxAttempts;
    private final long retentionDays;
    private final MeterRegistry meterRegistry;

    public OutboxRelayWorker(
            OutboxEventRepository outboxRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            String exchange,
            boolean messagingEnabled,
            boolean relayEnabled,
            int batchSize,
            int maxAttempts,
            long retentionDays
    ) {
        this(outboxRepository, rabbitTemplate, objectMapper, exchange, messagingEnabled,
                relayEnabled, batchSize, maxAttempts, retentionDays, null);
    }

    @Autowired
    public OutboxRelayWorker(
            OutboxEventRepository outboxRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            @Value("${app.messaging.exchange:edutrack.events}") String exchange,
            @Value("${app.messaging.enabled:true}") boolean messagingEnabled,
            @Value("${app.messaging.outbox.relay-enabled:true}") boolean relayEnabled,
            @Value("${app.messaging.outbox.batch-size:50}") int batchSize,
            @Value("${app.messaging.outbox.max-attempts:10}") int maxAttempts,
            @Value("${app.messaging.outbox.retention-days:7}") long retentionDays,
            MeterRegistry meterRegistry
    ) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.exchange = exchange;
        this.messagingEnabled = messagingEnabled;
        this.relayEnabled = relayEnabled;
        this.batchSize = Math.max(1, batchSize);
        this.maxAttempts = Math.max(1, maxAttempts);
        this.retentionDays = Math.max(1, retentionDays);
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            for (String outcome : List.of("published", "retry", "failed")) {
                Counter.builder("edutrack_outbox_relayed_total")
                        .description("Transactional outbox relay outcomes")
                        .tag("outcome", outcome)
                        .register(meterRegistry);
            }
        }
    }

    private void recordRelayMetric(String outcome) {
        if (meterRegistry != null) {
            Counter.builder("edutrack_outbox_relayed_total")
                    .description("Transactional outbox relay outcomes")
                    .tag("outcome", outcome)
                    .register(meterRegistry)
                    .increment();
        }
    }

    @Scheduled(fixedDelayString = "${app.messaging.outbox.poll-delay-ms:2000}")
    public void scheduledRelay() {
        if (!messagingEnabled || !relayEnabled) {
            return;
        }
        relayPendingBatch(Instant.now());
    }

    @Scheduled(cron = "${app.messaging.outbox.cleanup-cron:0 30 3 * * *}")
    @Transactional
    public long purgeOldPublishedEvents() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
        long deleted = outboxRepository.deleteByStatusAndPublishedAtBefore(OutboxEventStatus.PUBLISHED, cutoff);
        if (deleted > 0) {
            log.info("Purged {} published outbox event(s) older than {} days", deleted, retentionDays);
        }
        return deleted;
    }

    @Transactional
    public int relayPendingBatch() {
        return relayPendingBatch(Instant.now());
    }

    @Transactional
    public int relayPendingBatch(Instant now) {
        List<OutboxEvent> pending = outboxRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(
                OutboxEventStatus.PENDING,
                now,
                PageRequest.of(0, batchSize)
        );
        int publishedCount = 0;

        for (OutboxEvent row : pending) {
            try {
                GradeEvent event = objectMapper.readValue(row.getPayloadJson(), GradeEvent.class);
                rabbitTemplate.convertAndSend(exchange, row.getRoutingKey(), event);
                row.setStatus(OutboxEventStatus.PUBLISHED);
                row.setPublishedAt(Instant.now());
                row.setLastError(null);
                outboxRepository.save(row);
                publishedCount++;
                recordRelayMetric("published");
                log.info("Outbox relayed {} eventId={} aggregateId={}",
                        row.getRoutingKey(), row.getEventId(), row.getAggregateId());
            } catch (Exception ex) {
                int attempts = (row.getAttempts() == null ? 0 : row.getAttempts()) + 1;
                row.setAttempts(attempts);
                row.setLastError(truncate(ex.getMessage(), 480));
                if (attempts >= maxAttempts) {
                    row.setStatus(OutboxEventStatus.FAILED);
                    recordRelayMetric("failed");
                    log.error("Outbox event {} exhausted {} attempts and marked FAILED: {}",
                            row.getEventId(), maxAttempts, row.getLastError());
                } else {
                    long backoffSeconds = Math.min(300L, 1L << Math.min(attempts, 8));
                    row.setNextAttemptAt(now.plusSeconds(backoffSeconds));
                    recordRelayMetric("retry");
                    log.warn("Outbox relay failed for eventId={} (attempt {}/{}), retry in {}s: {}",
                            row.getEventId(), attempts, maxAttempts, backoffSeconds, row.getLastError());
                }
                outboxRepository.save(row);
            }
        }
        return publishedCount;
    }

    private String truncate(String msg, int maxLen) {
        if (msg == null) {
            return "Unknown broker relay error";
        }
        return msg.length() <= maxLen ? msg : msg.substring(0, maxLen);
    }
}
