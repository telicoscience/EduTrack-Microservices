package br.com.telico.student_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.com.telico.student_service.model.Student;

@Component
public class StudentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(StudentEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final boolean enabled;

    public StudentEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.exchange:edutrack.events}") String exchange,
            @Value("${app.messaging.enabled:true}") boolean enabled
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.enabled = enabled;
    }

    public void publishStudentCreated(Student student) {
        if (!enabled) {
            return;
        }
        StudentCreatedEvent event = StudentCreatedEvent.from(student);
        try {
            rabbitTemplate.convertAndSend(exchange, StudentCreatedEvent.ROUTING_KEY, event);
            log.info("Published {} eventId={} studentId={}", event.eventType(), event.eventId(), event.studentId());
        } catch (Exception ex) {
            // Desacoplamento: falha no broker não derruba o cadastro HTTP do aluno
            log.warn("Failed to publish {} for studentId={}: {}", event.eventType(), student.getId(), ex.getMessage());
        }
    }
}