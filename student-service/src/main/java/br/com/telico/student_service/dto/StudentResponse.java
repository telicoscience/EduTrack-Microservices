package br.com.telico.student_service.dto;

import br.com.telico.student_service.model.Student;

public record StudentResponse(
        Long id,
        String name,
        String cpf,
        String registration,
        String grade,
        String classGroup,
        String shift,
        String status,
        String guardianName,
        Double averageScore,
        Double attendanceRate,
        String identityUserId
) {

    public static StudentResponse full(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getName(),
                student.getCpf(),
                student.getRegistration(),
                student.getGrade(),
                student.getClassGroup(),
                student.getShift(),
                student.getStatus(),
                student.getGuardianName(),
                student.getAverageScore(),
                student.getAttendanceRate(),
                student.getIdentityUserId()
        );
    }

    public static StudentResponse withoutCpf(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getName(),
                null,
                student.getRegistration(),
                student.getGrade(),
                student.getClassGroup(),
                student.getShift(),
                student.getStatus(),
                student.getGuardianName(),
                student.getAverageScore(),
                student.getAttendanceRate(),
                null
        );
    }

    public static StudentResponse maskedCpf(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getName(),
                maskCpf(student.getCpf()),
                student.getRegistration(),
                student.getGrade(),
                student.getClassGroup(),
                student.getShift(),
                student.getStatus(),
                student.getGuardianName(),
                student.getAverageScore(),
                student.getAttendanceRate(),
                null
        );
    }

    public static String maskCpf(String rawCpf) {
        if (rawCpf == null || rawCpf.isBlank()) {
            return null;
        }
        String digits = rawCpf.replaceAll("\\D", "");
        if (digits.length() < 2) {
            return "***.***.***-**";
        }
        String lastTwo = digits.substring(digits.length() - 2);
        return "***.***.***-" + lastTwo;
    }
}
