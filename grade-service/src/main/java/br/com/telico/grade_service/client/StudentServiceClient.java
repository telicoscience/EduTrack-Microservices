package br.com.telico.grade_service.client;

import java.util.Set;

public interface StudentServiceClient {

    StudentSummary getStudent(Long studentId);

    Long getCurrentStudentId();

    Set<Long> getCurrentGuardianActiveStudentIds();

    record StudentSummary(Long id, String name, String registration, String status) {
    }
}
