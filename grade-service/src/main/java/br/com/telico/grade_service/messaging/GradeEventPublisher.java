package br.com.telico.grade_service.messaging;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.OutboxEvent;
import br.com.telico.grade_service.model.OutboxEventStatus;
import br.com.telico.grade_service.repository.OutboxEventRepository;

@Component
public class GradeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(GradeEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final boolean enabled;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final boolean outboxEnabled;

    /**
     * Direct-publish constructor retained for existing unit tests and feature-flagged fallback.
     */
    public GradeEventPublisher(
            RabbitTemplate rabbitTemplate,
            String exchange,
            boolean enabled
    ) {
        this(rabbitTemplate, exchange, enabled, null, null, false);
    }

    @Autowired
    public GradeEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.exchange:edutrack.events}") String exchange,
            @Value("${app.messaging.enabled:true}") boolean enabled,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            @Value("${app.messaging.outbox.enabled:true}") boolean outboxEnabled
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.enabled = enabled;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.outboxEnabled = outboxEnabled;
    }

    public void publishGradeCreated(Grade grade) {
        send(GradeEvent.created(grade));
    }

    public void publishGradePublished(Grade grade) {
        if (grade.getStatus() != GradeStatus.PUBLISHED) {
            return;
        }
        send(GradeEvent.published(grade));
    }

    private void send(GradeEvent event) {
        if (!enabled) {
            return;
        }
        if (outboxEnabled && outboxEventRepository != null && objectMapper != null) {
            enqueueOutbox(event);
            return;
        }
        try {
            rabbitTemplate.convertAndSend(exchange, event.eventType(), event);
            log.info("Published {} eventId={} gradeId={} studentId={}",
                    event.eventType(), event.eventId(), event.gradeId(), event.studentId());
        } catch (Exception ex) {
            log.warn("Failed to publish {} for gradeId={}: {}", event.eventType(), event.gradeId(), ex.getMessage());
        }
    }

    private void enqueueOutbox(GradeEvent event) {
        try {
            Instant now = Instant.now();
            OutboxEvent outbox = new OutboxEvent();
            outbox.setEventId(event.eventId());
            outbox.setAggregateType("GRADE");
            outbox.setAggregateId(event.gradeId());
            outbox.setRoutingKey(event.eventType());
            outbox.setPayloadJson(objectMapper.writeValueAsString(event));
            outbox.setStatus(OutboxEventStatus.PENDING);
            outbox.setAttempts(0);
            outbox.setNextAttemptAt(now);
            outbox.setCreatedAt(now);
            outboxEventRepository.save(outbox);
            log.info("Enqueued outbox {} eventId={} gradeId={}",
                    event.eventType(), event.eventId(), event.gradeId());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize GradeEvent for outbox persistence", ex);
        }
    }
}
