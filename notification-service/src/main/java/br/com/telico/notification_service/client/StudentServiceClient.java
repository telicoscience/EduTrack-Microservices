package br.com.telico.notification_service.client;

import java.util.Set;

public interface StudentServiceClient {

    Long getCurrentStudentId();

    Set<Long> getCurrentGuardianActiveStudentIds();
}
