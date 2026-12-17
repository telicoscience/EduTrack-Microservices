package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.time.LocalDate;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;

public record EnrollmentResponse(
        Long id,
        Long studentId,
        Long classroomId,
        String classroomName,
        String classroomGrade,
        String classroomShift,
        Long academicPeriodId,
        String academicPeriodCode,
        String academicPeriodName,
        Integer schoolYear,
        LocalDate enrollmentDate,
        EnrollmentStatus status,
        Instant statusChangedAt,
        String statusReason
) {
    public static EnrollmentResponse from(Enrollment enrollment) {
        Classroom classroom = enrollment.getClassroom();
        AcademicPeriod period = enrollment.getAcademicPeriod();
        return new EnrollmentResponse(
                enrollment.getId(),
                enrollment.getStudentId(),
                classroom.getId(),
                classroom.getName(),
                classroom.getGrade(),
                classroom.getShift(),
                period.getId(),
                period.getCode(),
                period.getName(),
                period.getSchoolYear(),
                enrollment.getEnrollmentDate(),
                enrollment.getStatus(),
                enrollment.getStatusChangedAt(),
                enrollment.getStatusReason()
        );
    }
}
