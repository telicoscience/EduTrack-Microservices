package br.com.telico.notification_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

    private final NotificationEventProcessor processor;

    public NotificationEventConsumer(NotificationEventProcessor processor) {
        this.processor = processor;
    }

    @RabbitListener(queues = "${app.messaging.queue:edutrack.notifications.queue}")
    public void onEvent(EduTrackEventMessage event) {
        log.debug("Received RabbitMQ event eventId={} eventType={}",
                event != null ? event.eventId() : null,
                event != null ? event.eventType() : null);
        processor.process(event);
    }
}
