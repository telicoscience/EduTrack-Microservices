package br.com.telico.activity_service.messaging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import br.com.telico.activity_service.model.Activity;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;

class ActivityEventPublisherTest {

    @Test
    void shouldPublishActivityCreatedEventWhenEnabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        ActivityEventPublisher publisher = new ActivityEventPublisher(rabbitTemplate, "edutrack.events", true);

        Activity activity = buildActivity();

        publisher.publishActivityCreated(activity);

        ArgumentCaptor<ActivityCreatedEvent> captor = ArgumentCaptor.forClass(ActivityCreatedEvent.class);
        verify(rabbitTemplate).convertAndSend(eq("edutrack.events"), eq("activity.created"), captor.capture());

        ActivityCreatedEvent event = captor.getValue();
        assertNotNull(event.eventId());
        assertNotNull(event.occurredAt());
        assertEquals("activity.created", event.eventType());
        assertEquals(20L, event.activityId());
        assertEquals("Prova de Matematica", event.title());
        assertEquals("EXAM", event.type());
        assertEquals("PUBLISHED", event.status());
        assertEquals(1L, event.classroomId());
        assertEquals(2L, event.subjectId());
        assertEquals(3L, event.academicPeriodId());
        assertEquals(new BigDecimal("10.00"), event.maxScore());
        assertEquals(LocalDate.of(2026, 5, 15), event.dueDate());
    }

    @Test
    void shouldSkipPublishingWhenDisabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        ActivityEventPublisher publisher = new ActivityEventPublisher(rabbitTemplate, "edutrack.events", false);

        publisher.publishActivityCreated(buildActivity());

        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }

    @Test
    void shouldSwallowBrokerExceptionSoActivityCreationDoesNotFail() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        doThrow(new AmqpConnectException(new RuntimeException("Broker offline")))
                .when(rabbitTemplate)
                .convertAndSend(eq("edutrack.events"), eq("activity.created"), any(Object.class));

        ActivityEventPublisher publisher = new ActivityEventPublisher(rabbitTemplate, "edutrack.events", true);

        assertDoesNotThrow(() -> publisher.publishActivityCreated(buildActivity()));
    }

    private Activity buildActivity() {
        Activity activity = new Activity();
        activity.setId(20L);
        activity.setTitle("Prova de Matematica");
        activity.setType(ActivityType.EXAM);
        activity.setStatus(ActivityStatus.PUBLISHED);
        activity.setClassroomId(1L);
        activity.setSubjectId(2L);
        activity.setAcademicPeriodId(3L);
        activity.setMaxScore(new BigDecimal("10.00"));
        activity.setDueDate(LocalDate.of(2026, 5, 15));
        return activity;
    }
}
