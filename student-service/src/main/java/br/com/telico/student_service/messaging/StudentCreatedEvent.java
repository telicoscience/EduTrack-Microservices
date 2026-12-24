package br.com.telico.student_service.messaging;

import java.time.Instant;
import java.util.UUID;

import br.com.telico.student_service.model.Student;

public record StudentCreatedEvent(
        String eventId,
        String eventType,
        Instant occurredAt,
        Long studentId,
        String studentName,
        String registration,
        String grade,
        String classGroup
) {
    public static final String ROUTING_KEY = "student.created";

    public static StudentCreatedEvent from(Student student) {
        return new StudentCreatedEvent(
                UUID.randomUUID().toString(),
                ROUTING_KEY,
                Instant.now(),
                student.getId(),
                student.getName(),
                student.getRegistration(),
                student.getGrade(),
                student.getClassGroup()
        );
    }
}