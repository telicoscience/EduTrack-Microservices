package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.classroom_service.dto.TeachingAssignmentRequest;
import br.com.telico.classroom_service.dto.TeachingAssignmentResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

public class TeachingAssignmentServiceTest {

    private TeachingAssignmentRepository assignmentRepository;
    private TeacherService teacherService;
    private ClassroomService classroomService;
    private SubjectService subjectService;
    private AcademicPeriodService academicPeriodService;
    private TeachingAssignmentService service;

    private Teacher activeTeacher;
    private Classroom classroom;
    private Subject activeSubject;
    private AcademicPeriod activePeriod;

    @BeforeEach
    void setUp() {
        assignmentRepository = Mockito.mock(TeachingAssignmentRepository.class);
        teacherService = Mockito.mock(TeacherService.class);
        classroomService = Mockito.mock(ClassroomService.class);
        subjectService = Mockito.mock(SubjectService.class);
        academicPeriodService = Mockito.mock(AcademicPeriodService.class);
        service = new TeachingAssignmentService(
                assignmentRepository, teacherService, classroomService, subjectService, academicPeriodService
        );

        activeTeacher = new Teacher(1L, "PROF-01", "Prof. Ana", "ana@school.example", "Math", null, true);
        classroom = new Classroom(2L, "A", "8th Grade", 2026, "Morning", 30);
        classroom.setSchoolCode("SCH-NORTH");
        activeSubject = new Subject(3L, "MAT-101", "Mathematics", null, 80, true);
        activePeriod = new AcademicPeriod(
                4L, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "SCH-NORTH"
        );

        when(teacherService.findEntityById(1L)).thenReturn(activeTeacher);
        when(classroomService.findById(2L)).thenReturn(classroom);
        when(subjectService.findEntityById(3L)).thenReturn(activeSubject);
        when(academicPeriodService.findEntityById(4L)).thenReturn(activePeriod);
    }

    @Test
    void shouldCreateTeachingAssignmentWithFullContext() {
        when(assignmentRepository.existsByTeacherIdAndClassroomIdAndSubjectIdAndAcademicPeriodIdAndStatus(
                1L, 2L, 3L, 4L, TeachingAssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.saveAndFlush(any(TeachingAssignment.class))).thenAnswer(inv -> {
            TeachingAssignment a = inv.getArgument(0);
            a.setId(10L);
            return a;
        });

        TeachingAssignmentResponse response = service.create(buildRequest(null, null));

        assertEquals(10L, response.id());
        assertEquals("Prof. Ana", response.teacherName());
        assertEquals("A", response.classroomName());
        assertEquals("SCH-NORTH", response.schoolCode());
        assertEquals("MAT-101", response.subjectCode());
        assertEquals(LocalDate.of(2026, 2, 1), response.startDate());
        assertEquals(LocalDate.of(2026, 6, 30), response.endDate());
        assertEquals(TeachingAssignmentStatus.ACTIVE, response.status());
    }

    @Test
    void shouldRejectDuplicateActiveAssignment() {
        when(assignmentRepository.existsByTeacherIdAndClassroomIdAndSubjectIdAndAcademicPeriodIdAndStatus(
                1L, 2L, 3L, 4L, TeachingAssignmentStatus.ACTIVE)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest(null, null)));
    }

    @Test
    void shouldRejectInactiveTeacher() {
        activeTeacher.setActive(false);
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest(null, null)));
    }

    @Test
    void shouldRejectInactiveSubject() {
        activeSubject.setActive(false);
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest(null, null)));
    }

    @Test
    void shouldRejectClosedAcademicPeriod() {
        activePeriod.setStatus(AcademicPeriodStatus.CLOSED);
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest(null, null)));
    }

    @Test
    void shouldRejectDatesOutsideAcademicPeriod() {
        TeachingAssignmentRequest outOfBounds = buildRequest(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 6, 30));
        assertThrows(BusinessRuleException.class, () -> service.create(outOfBounds));
    }

    @Test
    void shouldDeactivateAssignmentPreservingHistory() {
        TeachingAssignment assignment = new TeachingAssignment(
                10L, activeTeacher, classroom, activeSubject, activePeriod,
                4, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), TeachingAssignmentStatus.ACTIVE
        );
        when(assignmentRepository.findById(10L)).thenReturn(Optional.of(assignment));
        when(assignmentRepository.saveAndFlush(any(TeachingAssignment.class))).thenAnswer(inv -> inv.getArgument(0));

        TeachingAssignmentResponse response = service.deactivate(10L);
        assertEquals(TeachingAssignmentStatus.INACTIVE, response.status());
    }

    private TeachingAssignmentRequest buildRequest(LocalDate start, LocalDate end) {
        TeachingAssignmentRequest request = new TeachingAssignmentRequest();
        request.setTeacherId(1L);
        request.setClassroomId(2L);
        request.setSubjectId(3L);
        request.setAcademicPeriodId(4L);
        request.setWeeklyHours(4);
        request.setStartDate(start);
        request.setEndDate(end);
        return request;
    }
}
