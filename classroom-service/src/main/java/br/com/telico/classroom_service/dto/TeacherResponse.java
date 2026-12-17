package br.com.telico.classroom_service.dto;

import br.com.telico.classroom_service.model.Teacher;

public record TeacherResponse(
        Long id,
        String employeeCode,
        String name,
        String email,
        String specialization,
        String identityUserId,
        Boolean active
) {
    public static TeacherResponse from(Teacher teacher) {
        return new TeacherResponse(
                teacher.getId(),
                teacher.getEmployeeCode(),
                teacher.getName(),
                teacher.getEmail(),
                teacher.getSpecialization(),
                teacher.getIdentityUserId(),
                teacher.getActive()
        );
    }
}
