package br.com.telico.classroom_service.client;

import java.util.Set;

public interface StudentServiceClient {

    void verifyStudentExists(Long studentId);

    Long getCurrentStudentId();

    Set<Long> getCurrentGuardianActiveStudentIds();
}
