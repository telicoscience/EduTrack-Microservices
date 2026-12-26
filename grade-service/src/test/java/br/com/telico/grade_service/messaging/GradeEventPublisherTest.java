package br.com.telico.grade_service.messaging;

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

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

class GradeEventPublisherTest {

    @Test
    void shouldPublishGradeCreatedEventWhenEnabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        GradeEventPublisher publisher = new GradeEventPublisher(rabbitTemplate, "edutrack.events", true);

        publisher.publishGradeCreated(buildGrade(GradeStatus.DRAFT));

        ArgumentCaptor<GradeEvent> captor = ArgumentCaptor.forClass(GradeEvent.class);
        verify(rabbitTemplate).convertAndSend(eq("edutrack.events"), eq("grade.created"), captor.capture());

        GradeEvent event = captor.getValue();
        assertNotNull(event.eventId());
        assertNotNull(event.occurredAt());
        assertEquals("grade.created", event.eventType());
        assertEquals(30L, event.gradeId());
        assertEquals(10L, event.studentId());
        assertEquals(20L, event.activityId());
        assertEquals("DRAFT", event.status());
    }

    @Test
    void shouldPublishGradePublishedEventWhenStatusIsPublished() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        GradeEventPublisher publisher = new GradeEventPublisher(rabbitTemplate, "edutrack.events", true);

        publisher.publishGradePublished(buildGrade(GradeStatus.PUBLISHED));

        ArgumentCaptor<GradeEvent> captor = ArgumentCaptor.forClass(GradeEvent.class);
        verify(rabbitTemplate).convertAndSend(eq("edutrack.events"), eq("grade.published"), captor.capture());

        GradeEvent event = captor.getValue();
        assertNotNull(event.eventId());
        assertEquals("grade.published", event.eventType());
        assertEquals("PUBLISHED", event.status());
        assertEquals(new BigDecimal("9.50"), event.score());
    }

    @Test
    void shouldNeverPublishGradePublishedEventForDraftGrade() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        GradeEventPublisher publisher = new GradeEventPublisher(rabbitTemplate, "edutrack.events", true);

        publisher.publishGradePublished(buildGrade(GradeStatus.DRAFT));

        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }

    @Test
    void shouldSkipPublishingWhenDisabled() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        GradeEventPublisher publisher = new GradeEventPublisher(rabbitTemplate, "edutrack.events", false);

        publisher.publishGradePublished(buildGrade(GradeStatus.PUBLISHED));

        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }

    @Test
    void shouldSwallowBrokerExceptionSoGradeRecordingDoesNotFail() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        doThrow(new AmqpConnectException(new RuntimeException("Broker offline")))
                .when(rabbitTemplate)
                .convertAndSend(eq("edutrack.events"), eq("grade.published"), any(Object.class));

        GradeEventPublisher publisher = new GradeEventPublisher(rabbitTemplate, "edutrack.events", true);

        assertDoesNotThrow(() -> publisher.publishGradePublished(buildGrade(GradeStatus.PUBLISHED)));
    }

    private Grade buildGrade(GradeStatus status) {
        Grade grade = new Grade();
        grade.setId(30L);
        grade.setStudentId(10L);
        grade.setActivityId(20L);
        grade.setClassroomId(1L);
        grade.setSubjectId(2L);
        grade.setAcademicPeriodId(3L);
        grade.setActivityTitle("Prova Bimestral");
        grade.setActivityType("EXAM");
        grade.setActivityMaxScore(new BigDecimal("10.00"));
        grade.setActivityWeight(BigDecimal.ONE);
        grade.setScore(new BigDecimal("9.50"));
        grade.setStatus(status);
        return grade;
    }
}
