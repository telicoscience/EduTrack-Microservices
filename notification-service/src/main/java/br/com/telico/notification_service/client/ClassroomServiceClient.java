package br.com.telico.notification_service.client;

import java.util.List;

public interface ClassroomServiceClient {

    List<TeachingAssignmentSummary> getCurrentTeacherActiveAssignments();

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
