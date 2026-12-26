package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;

public record TeachingAssignmentResponse(
        Long id,
        Long teacherId,
        String teacherName,
        String teacherEmployeeCode,
        Long classroomId,
        String classroomName,
        String classroomGrade,
        String classroomShift,
        Integer schoolYear,
        String schoolCode,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long academicPeriodId,
        String academicPeriodCode,
        String academicPeriodName,
        Integer weeklyHours,
        LocalDate startDate,
        LocalDate endDate,
        TeachingAssignmentStatus status
) {
    public static TeachingAssignmentResponse from(TeachingAssignment assignment) {
        Teacher teacher = assignment.getTeacher();
        Classroom classroom = assignment.getClassroom();
        Subject subject = assignment.getSubject();
        AcademicPeriod period = assignment.getAcademicPeriod();
        String effectiveSchoolCode = classroom.getSchoolCode() != null
                ? classroom.getSchoolCode()
                : period.getSchoolCode();

        return new TeachingAssignmentResponse(
                assignment.getId(),
                teacher.getId(),
                teacher.getName(),
                teacher.getEmployeeCode(),
                classroom.getId(),
                classroom.getName(),
                classroom.getGrade(),
                classroom.getShift(),
                period.getSchoolYear(),
                effectiveSchoolCode,
                subject.getId(),
                subject.getCode(),
                subject.getName(),
                period.getId(),
                period.getCode(),
                period.getName(),
                assignment.getWeeklyHours(),
                assignment.getStartDate(),
                assignment.getEndDate(),
                assignment.getStatus()
        );
    }
}
