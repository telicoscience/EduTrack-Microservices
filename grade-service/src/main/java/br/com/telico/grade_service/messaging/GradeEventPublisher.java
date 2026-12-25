package br.com.telico.grade_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

@Component
public class GradeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(GradeEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final boolean enabled;

    public GradeEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.exchange:edutrack.events}") String exchange,
            @Value("${app.messaging.enabled:true}") boolean enabled
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.enabled = enabled;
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
        try {
            rabbitTemplate.convertAndSend(exchange, event.eventType(), event);
            log.info("Published {} eventId={} gradeId={} studentId={}",
                    event.eventType(), event.eventId(), event.gradeId(), event.studentId());
        } catch (Exception ex) {
            log.warn("Failed to publish {} for gradeId={}: {}", event.eventType(), event.gradeId(), ex.getMessage());
        }
    }
}