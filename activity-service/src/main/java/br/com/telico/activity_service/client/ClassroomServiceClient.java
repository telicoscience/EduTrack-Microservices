package br.com.telico.activity_service.client;

import java.time.LocalDate;
import java.util.List;

public interface ClassroomServiceClient {

    ClassroomSummary getClassroom(Long classroomId);

    SubjectSummary getSubject(Long subjectId);

    AcademicPeriodSummary getAcademicPeriod(Long academicPeriodId);

    TeachingAssignmentSummary getTeachingAssignment(Long teachingAssignmentId);

    List<TeachingAssignmentSummary> getCurrentTeacherActiveAssignments();

    record ClassroomSummary(Long id, String name, String grade, Integer schoolYear, String shift, String schoolCode) {
    }

    record SubjectSummary(Long id, String code, String name, Boolean active) {
    }

    record AcademicPeriodSummary(
            Long id,
            String code,
            String name,
            Integer schoolYear,
            LocalDate startDate,
            LocalDate endDate,
            String status
    ) {
    }

    record TeachingAssignmentSummary(
            Long id,
            Long teacherId,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            String status
    ) {
    }
}
