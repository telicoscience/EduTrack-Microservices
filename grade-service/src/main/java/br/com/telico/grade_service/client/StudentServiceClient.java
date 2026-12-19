package br.com.telico.grade_service.client;

public interface StudentServiceClient {
    StudentSummary getStudent(Long studentId);

    record StudentSummary(Long id, String name, String registration, String status) {
    }
}
