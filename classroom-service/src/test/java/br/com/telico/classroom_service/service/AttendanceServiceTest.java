package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.telico.classroom_service.dto.DailyAttendanceRequest;
import br.com.telico.classroom_service.dto.TermAttendanceGridResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.AttendanceRecord;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.AttendanceStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

class AttendanceServiceTest {

    private AttendanceSessionRepository sessionRepository;
    private TeachingAssignmentRepository assignmentRepository;
    private EnrollmentRepository enrollmentRepository;
    private SchoolCalendarEventRepository calendarEventRepository;
    private ClassroomAccessPolicy accessPolicy;
    private AttendanceService service;

    private TeachingAssignment assignment;
    private AcademicPeriod period;
    private Classroom classroom;
    private AuthenticatedUser teacherUser;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(AttendanceSessionRepository.class);
        assignmentRepository = mock(TeachingAssignmentRepository.class);
        enrollmentRepository = mock(EnrollmentRepository.class);
        calendarEventRepository = mock(SchoolCalendarEventRepository.class);
        accessPolicy = mock(ClassroomAccessPolicy.class);
        service = new AttendanceService(
                sessionRepository,
                assignmentRepository,
                enrollmentRepository,
                calendarEventRepository,
                accessPolicy,
                new BigDecimal("75.00")
        );

        period = new AcademicPeriod(
                10L, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "NORTH"
        );
        classroom = new Classroom(1L, "A", "8th Grade", 2026, "Morning", 30);
        classroom.setSchoolCode("NORTH");
        Subject subject = new Subject(2L, "MAT-101", "Mathematics", null, 80, true);
        Teacher teacher = new Teacher();
        teacher.setId(5L);
        teacher.setName("Prof. Ana");
        teacher.setActive(true);

        assignment = new TeachingAssignment();
        assignment.setId(100L);
        assignment.setTeacher(teacher);
        assignment.setClassroom(classroom);
        assignment.setSubject(subject);
        assignment.setAcademicPeriod(period);
        assignment.setStatus(TeachingAssignmentStatus.ACTIVE);

        teacherUser = new AuthenticatedUser("201", "ana@edutrack.local", "Prof. Ana", "TEACHER", 5L, "jwt");
        when(assignmentRepository.findById(100L)).thenReturn(Optional.of(assignment));
        doNothing().when(accessPolicy).assertCanAccessTeachingAssignment(assignment, teacherUser);
    }

    @Test
    void rejectsAttendanceOnSchoolWideHolidayAndForUnenrolledStudents() {
        SchoolCalendarEvent holiday = new SchoolCalendarEvent();
        holiday.setAcademicPeriod(period);
        holiday.setSchoolCode("NORTH");
        holiday.setEventDate(LocalDate.of(2026, 4, 21));
        holiday.setEventType(SchoolCalendarEventType.HOLIDAY);
        holiday.setTitle("Tiradentes");
        holiday.setActive(true);
        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of(holiday));

        DailyAttendanceRequest.StudentAttendanceEntry entry = new DailyAttendanceRequest.StudentAttendanceEntry();
        entry.setStudentId(501L);
        entry.setStatus(AttendanceStatus.PRESENT);

        DailyAttendanceRequest holidayReq = new DailyAttendanceRequest();
        holidayReq.setAttendanceDate(LocalDate.of(2026, 4, 21));
        holidayReq.setTeachingPeriods(2);
        holidayReq.setEntries(List.of(entry));

        assertThrows(BusinessRuleException.class, () -> service.saveDailyAttendance(100L, holidayReq, teacherUser));

        // Now test non-holiday date with unenrolled student
        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of());
        when(enrollmentRepository.findFiltered(null, 1L, 10L, EnrollmentStatus.ACTIVE)).thenReturn(List.of());
        DailyAttendanceRequest unenrolledReq = new DailyAttendanceRequest();
        unenrolledReq.setAttendanceDate(LocalDate.of(2026, 4, 22));
        unenrolledReq.setTeachingPeriods(2);
        unenrolledReq.setEntries(List.of(entry));

        assertThrows(BusinessRuleException.class, () -> service.saveDailyAttendance(100L, unenrolledReq, teacherUser));
    }

    @Test
    void computesTermGridPercentagesByTeachingPeriodsAndFlagsBelowThreshold() {
        Enrollment e1 = new Enrollment(1L, 501L, classroom, period, LocalDate.of(2026, 2, 1), EnrollmentStatus.ACTIVE, Instant.now(), null);
        Enrollment e2 = new Enrollment(2L, 502L, classroom, period, LocalDate.of(2026, 2, 1), EnrollmentStatus.ACTIVE, Instant.now(), null);
        when(enrollmentRepository.findFiltered(null, 1L, 10L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(e1, e2));

        AttendanceSession s1 = buildSession(1L, LocalDate.of(2026, 4, 10), 2, List.of(
                buildRecord(501L, AttendanceStatus.PRESENT),
                buildRecord(502L, AttendanceStatus.ABSENT)
        ));
        AttendanceSession s2 = buildSession(2L, LocalDate.of(2026, 4, 12), 2, List.of(
                buildRecord(501L, AttendanceStatus.EXCUSED),
                buildRecord(502L, AttendanceStatus.PRESENT)
        ));
        when(sessionRepository.findByAssignmentWithRecords(100L)).thenReturn(List.of(s1, s2));

        TermAttendanceGridResponse grid = service.getTermGrid(100L, teacherUser);
        assertEquals(2, grid.totalRecordedSessions());
        assertEquals(4, grid.totalRecordedPeriods());
        assertEquals(new BigDecimal("75.00"), grid.minimumAttendancePercentage());
        assertEquals("TEACHING_PERIODS", grid.denominatorUnit());

        TermAttendanceGridResponse.StudentRow ana = grid.students().get(0);
        assertEquals(501L, ana.studentId());
        assertEquals(new BigDecimal("100.00"), ana.attendancePercentage());
        assertFalse(ana.belowThreshold());
        assertNull(ana.thresholdReason());

        TermAttendanceGridResponse.StudentRow bruno = grid.students().get(1);
        assertEquals(502L, bruno.studentId());
        assertEquals(2, bruno.absentPeriods());
        assertEquals(new BigDecimal("50.00"), bruno.attendancePercentage());
        assertTrue(bruno.belowThreshold());
        assertTrue(bruno.thresholdReason().contains("below minimum 75.00%"));
    }

    private AttendanceSession buildSession(Long id, LocalDate date, int periods, List<AttendanceRecord> records) {
        AttendanceSession s = new AttendanceSession();
        s.setId(id);
        s.setTeachingAssignment(assignment);
        s.setAttendanceDate(date);
        s.setTeachingPeriods(periods);
        s.setRecords(new ArrayList<>(records));
        return s;
    }

    private AttendanceRecord buildRecord(Long studentId, AttendanceStatus status) {
        AttendanceRecord r = new AttendanceRecord();
        r.setStudentId(studentId);
        r.setStatus(status);
        r.setUpdatedAt(Instant.now());
        return r;
    }
}
