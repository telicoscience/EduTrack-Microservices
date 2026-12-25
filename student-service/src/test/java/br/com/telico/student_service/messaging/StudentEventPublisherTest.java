package br.com.telico.student_service.messaging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import br.com.telico.student_service.model.Student;

class StudentEventPublisherTest {

    @Test
    void shouldPublishStudentCreatedEventWhenEnabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        StudentEventPublisher publisher = new StudentEventPublisher(rabbitTemplate, "edutrack.events", true);

        Student student = new Student(10L, "Ana Souza");
        student.setRegistration("2026100");
        student.setGrade("9th grade");
        student.setClassGroup("A");

        publisher.publishStudentCreated(student);

        ArgumentCaptor<StudentCreatedEvent> captor = ArgumentCaptor.forClass(StudentCreatedEvent.class);
        verify(rabbitTemplate).convertAndSend(eq("edutrack.events"), eq("student.created"), captor.capture());

        StudentCreatedEvent event = captor.getValue();
        assertNotNull(event.eventId());
        assertNotNull(event.occurredAt());
        assertEquals("student.created", event.eventType());
        assertEquals(10L, event.studentId());
        assertEquals("Ana Souza", event.studentName());
        assertEquals("2026100", event.registration());
        assertEquals("9th grade", event.grade());
        assertEquals("A", event.classGroup());
    }

    @Test
    void shouldSkipPublishingWhenDisabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        StudentEventPublisher publisher = new StudentEventPublisher(rabbitTemplate, "edutrack.events", false);

        publisher.publishStudentCreated(new Student(10L, "Ana Souza"));

        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }

    @Test
    void shouldSwallowBrokerExceptionSoStudentCreationDoesNotFail() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        doThrow(new AmqpConnectException(new RuntimeException("Broker offline")))
                .when(rabbitTemplate)
                .convertAndSend(eq("edutrack.events"), eq("student.created"), any(Object.class));

        StudentEventPublisher publisher = new StudentEventPublisher(rabbitTemplate, "edutrack.events", true);

        assertDoesNotThrow(() -> publisher.publishStudentCreated(new Student(10L, "Ana Souza")));
    }
}
