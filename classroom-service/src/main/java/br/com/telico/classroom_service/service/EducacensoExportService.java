package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;

/**
 * Versioned INEP Educacenso pipe-delimited export generator and structural validator
 * (Epic #138 / Issue #141, layout 2026-v1).
 */
@Service
public class EducacensoExportService {

    public static final String LAYOUT_VERSION = "2026-v1";

    public record ValidationIssue(String recordType, String entityRef, String code, String message) {}

    public record EducacensoValidationReport(
            String schoolCode,
            int censusYear,
            String layoutVersion,
            Instant validatedAt,
            boolean valid,
            int classroomCount,
            int teacherCount,
            int assignmentCount,
            int enrollmentCount,
            List<ValidationIssue> issues
    ) {}

    private final ClassroomRepository classroomRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;

    public EducacensoExportService(
            ClassroomRepository classroomRepository,
            TeachingAssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository
    ) {
        this.classroomRepository = classroomRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    @Transactional(readOnly = true)
    public EducacensoValidationReport validate(String schoolCode, int censusYear, AuthenticatedUser user) {
        requireManager(user);
        String normalizedSchool = normalizeSchool(schoolCode);
        List<ValidationIssue> issues = new ArrayList<>();

        if (normalizedSchool == null) {
            issues.add(new ValidationIssue("00", "SCHOOL", "MISSING_SCHOOL_CODE", "schoolCode is required for Educacenso Registro 00"));
            return new EducacensoValidationReport(null, censusYear, LAYOUT_VERSION, Instant.now(), false, 0, 0, 0, 0, issues);
        }

        List<Classroom> classrooms = findSchoolClassrooms(normalizedSchool, censusYear);
        if (classrooms.isEmpty()) {
            issues.add(new ValidationIssue("20", normalizedSchool, "NO_CLASSROOMS_FOUND",
                    "No classrooms found for school " + normalizedSchool + " in census year " + censusYear));
        }

        Set<Long> classroomIds = new LinkedHashSet<>();
        for (Classroom c : classrooms) {
            classroomIds.add(c.getId());
            if (c.getName() == null || c.getName().isBlank()) {
                issues.add(new ValidationIssue("20", "classroom#" + c.getId(), "MISSING_CLASSROOM_NAME", "Classroom name is required"));
            }
            if (c.getGrade() == null || c.getGrade().isBlank()) {
                issues.add(new ValidationIssue("20", "classroom#" + c.getId(), "MISSING_STAGE_GRADE", "Classroom grade/stage is required"));
            }
            if (c.getShift() == null || c.getShift().isBlank()) {
                issues.add(new ValidationIssue("20", "classroom#" + c.getId(), "MISSING_SHIFT", "Classroom shift is required"));
            }
            if (c.getCapacity() == null || c.getCapacity() <= 0) {
                issues.add(new ValidationIssue("20", "classroom#" + c.getId(), "INVALID_CAPACITY", "Classroom capacity must be positive"));
            }
        }

        List<TeachingAssignment> assignments = assignmentRepository.findFiltered(null, null, null, null, TeachingAssignmentStatus.ACTIVE)
                .stream()
                .filter(ta -> classroomIds.contains(ta.getClassroom().getId()))
                .toList();

        Set<Long> teacherIds = new LinkedHashSet<>();
        for (TeachingAssignment ta : assignments) {
            teacherIds.add(ta.getTeacher().getId());
            if (ta.getTeacher().getEmployeeCode() == null || ta.getTeacher().getEmployeeCode().isBlank()) {
                issues.add(new ValidationIssue("30", "teacher#" + ta.getTeacher().getId(), "MISSING_EMPLOYEE_CODE",
                        "Teacher employeeCode is required for Registro 30"));
            }
        }

        List<Enrollment> enrollments = enrollmentRepository.findFiltered(null, null, null, EnrollmentStatus.ACTIVE)
                .stream()
                .filter(e -> classroomIds.contains(e.getClassroom().getId()))
                .toList();

        if (!classrooms.isEmpty() && enrollments.isEmpty()) {
            issues.add(new ValidationIssue("60", normalizedSchool, "NO_ACTIVE_ENROLLMENTS",
                    "At least one active student enrollment is expected for Registro 60"));
        }

        return new EducacensoValidationReport(
                normalizedSchool,
                censusYear,
                LAYOUT_VERSION,
                Instant.now(),
                issues.isEmpty(),
                classrooms.size(),
                teacherIds.size(),
                assignments.size(),
                enrollments.size(),
                issues
        );
    }

    @Transactional(readOnly = true)
    public String exportPipeDelimited(String schoolCode, int censusYear, AuthenticatedUser user) {
        requireManager(user);
        String normalizedSchool = normalizeSchool(schoolCode);
        if (normalizedSchool == null) {
            throw new IllegalArgumentException("schoolCode is required for Educacenso export");
        }

        List<Classroom> classrooms = findSchoolClassrooms(normalizedSchool, censusYear);
        Set<Long> classroomIds = new LinkedHashSet<>();
        for (Classroom c : classrooms) {
            classroomIds.add(c.getId());
        }

        List<TeachingAssignment> assignments = assignmentRepository.findFiltered(null, null, null, null, TeachingAssignmentStatus.ACTIVE)
                .stream()
                .filter(ta -> classroomIds.contains(ta.getClassroom().getId()))
                .toList();

        List<Enrollment> enrollments = enrollmentRepository.findFiltered(null, null, null, EnrollmentStatus.ACTIVE)
                .stream()
                .filter(e -> classroomIds.contains(e.getClassroom().getId()))
                .toList();

        StringBuilder sb = new StringBuilder();
        // Registro 00 — School identification
        sb.append(pipeRow("00", normalizedSchool, String.valueOf(censusYear), LAYOUT_VERSION, "ACTIVE", "MUNICIPAL"));
        // Registro 10 — School infrastructure baseline
        sb.append(pipeRow("10", normalizedSchool, String.valueOf(classrooms.size()), "STANDARD"));
        // Registro 20 — Classrooms
        for (Classroom c : classrooms) {
            sb.append(pipeRow("20", normalizedSchool, String.valueOf(c.getId()), c.getName(), c.getGrade(),
                    c.getShift(), String.valueOf(c.getCapacity())));
        }
        // Registro 30 — Physical persons (distinct teachers and enrolled student IDs — zero raw CPF)
        Set<Long> emittedTeachers = new LinkedHashSet<>();
        for (TeachingAssignment ta : assignments) {
            Teacher t = ta.getTeacher();
            if (emittedTeachers.add(t.getId())) {
                sb.append(pipeRow("30", normalizedSchool, "TEACHER", String.valueOf(t.getId()),
                        safe(t.getEmployeeCode()), safe(t.getName())));
            }
        }
        Set<Long> emittedStudents = new LinkedHashSet<>();
        for (Enrollment e : enrollments) {
            if (emittedStudents.add(e.getStudentId())) {
                sb.append(pipeRow("30", normalizedSchool, "STUDENT", String.valueOf(e.getStudentId())));
            }
        }
        // Registro 40 — School management
        sb.append(pipeRow("40", normalizedSchool, user != null ? safe(user.email()) : "manager@edutrack.local", "PRINCIPAL"));
        // Registro 50 — Teaching assignments
        for (TeachingAssignment ta : assignments) {
            sb.append(pipeRow("50", normalizedSchool, String.valueOf(ta.getId()),
                    String.valueOf(ta.getTeacher().getId()), String.valueOf(ta.getClassroom().getId()),
                    safe(ta.getSubject().getCode()), String.valueOf(ta.getWeeklyHours() != null ? ta.getWeeklyHours() : 0)));
        }
        // Registro 60 — Student enrollments
        for (Enrollment e : enrollments) {
            sb.append(pipeRow("60", normalizedSchool, String.valueOf(e.getId()),
                    String.valueOf(e.getStudentId()), String.valueOf(e.getClassroom().getId()),
                    safe(e.getAcademicPeriod().getCode()), String.valueOf(e.getEnrollmentDate())));
        }
        return sb.toString();
    }

    private List<Classroom> findSchoolClassrooms(String normalizedSchool, int censusYear) {
        return classroomRepository.findAll().stream()
                .filter(c -> c.getSchoolCode() != null && normalizedSchool.equalsIgnoreCase(c.getSchoolCode()))
                .filter(c -> c.getSchoolYear() != null && c.getSchoolYear() == censusYear)
                .toList();
    }

    private void requireManager(AuthenticatedUser user) {
        if (user == null || !user.isManager()) {
            throw new AccessDeniedException("Only MANAGER users can validate or export INEP Educacenso files");
        }
    }

    private String normalizeSchool(String code) {
        return (code == null || code.isBlank()) ? null : code.trim().toUpperCase();
    }

    private String pipeRow(String... cols) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) row.append('|');
            row.append(safe(cols[i]).replace("|", "/").replace("\r", " ").replace("\n", " "));
        }
        row.append('\n');
        return row.toString();
    }

    private String safe(String v) {
        return v == null ? "" : v.trim();
    }
}
