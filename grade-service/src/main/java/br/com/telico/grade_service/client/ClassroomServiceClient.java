package br.com.telico.grade_service.client;

import java.util.List;

public interface ClassroomServiceClient {

    List<TeachingAssignmentSummary> getCurrentTeacherActiveAssignments();

    boolean hasValidEnrollment(Long studentId, Long classroomId, Long academicPeriodId);

    record EnrollmentSummary(Long studentId, Long classroomId, Long academicPeriodId, String status) {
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
