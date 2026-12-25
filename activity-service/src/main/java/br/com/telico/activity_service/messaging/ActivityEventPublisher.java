package br.com.telico.activity_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.com.telico.activity_service.model.Activity;

@Component
public class ActivityEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ActivityEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final boolean enabled;

    public ActivityEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.exchange:edutrack.events}") String exchange,
            @Value("${app.messaging.enabled:true}") boolean enabled
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.enabled = enabled;
    }

    public void publishActivityCreated(Activity activity) {
        if (!enabled) {
            return;
        }
        ActivityCreatedEvent event = ActivityCreatedEvent.from(activity);
        try {
            rabbitTemplate.convertAndSend(exchange, ActivityCreatedEvent.ROUTING_KEY, event);
            log.info("Published {} eventId={} activityId={}", event.eventType(), event.eventId(), event.activityId());
        } catch (Exception ex) {
            log.warn("Failed to publish {} for activityId={}: {}", event.eventType(), activity.getId(), ex.getMessage());
        }
    }
}