package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.telico.classroom_service.dto.CopyLessonJournalPreviewResponse;
import br.com.telico.classroom_service.dto.CopyLessonJournalRequest;
import br.com.telico.classroom_service.dto.LessonJournalRequest;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.LessonJournalEntry;
import br.com.telico.classroom_service.model.LessonJournalStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

class LessonJournalServiceTest {

    private LessonJournalRepository journalRepository;
    private TeachingAssignmentRepository assignmentRepository;
    private SchoolCalendarEventRepository calendarEventRepository;
    private ClassroomAccessPolicy accessPolicy;
    private LessonJournalService service;

    private AcademicPeriod period;
    private TeachingAssignment ta1;
    private TeachingAssignment ta2;
    private AuthenticatedUser teacherUser;

    @BeforeEach
    void setUp() {
        journalRepository = mock(LessonJournalRepository.class);
        assignmentRepository = mock(TeachingAssignmentRepository.class);
        calendarEventRepository = mock(SchoolCalendarEventRepository.class);
        accessPolicy = mock(ClassroomAccessPolicy.class);
        service = new LessonJournalService(journalRepository, assignmentRepository, calendarEventRepository, accessPolicy);

        period = new AcademicPeriod(
                10L, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "NORTH"
        );
        Classroom c1 = new Classroom(1L, "A", "8th Grade", 2026, "Morning", 30);
        c1.setSchoolCode("NORTH");
        Classroom c2 = new Classroom(2L, "B", "8th Grade", 2026, "Afternoon", 30);
        c2.setSchoolCode("NORTH");
        Subject subj = new Subject(20L, "MAT-101", "Mathematics", null, 80, true);
        Teacher teacher = new Teacher();
        teacher.setId(5L);
        teacher.setName("Prof. Ana");
        teacher.setActive(true);

        ta1 = buildAssignment(101L, teacher, c1, subj, period);
        ta2 = buildAssignment(102L, teacher, c2, subj, period);
        teacherUser = new AuthenticatedUser("201", "ana@edutrack.local", "Prof. Ana", "TEACHER", 5L, "jwt");

        when(assignmentRepository.findById(101L)).thenReturn(Optional.of(ta1));
        when(assignmentRepository.findById(102L)).thenReturn(Optional.of(ta2));
        doNothing().when(accessPolicy).assertCanAccessTeachingAssignment(any(), any());
    }

    @Test
    void rejectsJournalOnHolidayAndDuplicateActiveDate() {
        SchoolCalendarEvent holiday = new SchoolCalendarEvent();
        holiday.setAcademicPeriod(period);
        holiday.setSchoolCode("NORTH");
        holiday.setEventDate(LocalDate.of(2026, 4, 21));
        holiday.setEventType(SchoolCalendarEventType.HOLIDAY);
        holiday.setTitle("Tiradentes");
        holiday.setActive(true);
        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of(holiday));

        LessonJournalRequest holidayReq = new LessonJournalRequest();
        holidayReq.setLessonDate(LocalDate.of(2026, 4, 21));
        holidayReq.setTeachingPeriods(2);
        holidayReq.setTopic("Fractions");
        holidayReq.setContentSummary("Practice");

        assertThrows(BusinessRuleException.class, () -> service.createEntry(101L, holidayReq, teacherUser));

        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of());
        when(journalRepository.existsByActiveScopeKey("101:2026-04-22")).thenReturn(true);
        LessonJournalRequest dupReq = new LessonJournalRequest();
        dupReq.setLessonDate(LocalDate.of(2026, 4, 22));
        dupReq.setTeachingPeriods(2);
        dupReq.setTopic("Fractions");
        dupReq.setContentSummary("Practice");

        assertThrows(DuplicateResourceException.class, () -> service.createEntry(101L, dupReq, teacherUser));
    }

    @Test
    void previewsCopyAsDraftDetectsConflictsAndBlocksPartialWrites() {
        LessonJournalEntry source = new LessonJournalEntry();
        source.setId(50L);
        source.setTeachingAssignment(ta1);
        source.setLessonDate(LocalDate.of(2026, 4, 10));
        source.setTeachingPeriods(2);
        source.setTopic("Linear Equations");
        source.setContentSummary("Guided problem solving");
        source.setStatus(LessonJournalStatus.RECORDED);
        source.setCreatedAt(Instant.now());
        source.setUpdatedAt(Instant.now());

        when(journalRepository.findById(50L)).thenReturn(Optional.of(source));
        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of());
        when(journalRepository.existsByActiveScopeKey("102:2026-04-11")).thenReturn(false);
        when(journalRepository.existsByActiveScopeKey("102:2026-04-12")).thenReturn(true);

        CopyLessonJournalRequest.CopyTarget t1 = new CopyLessonJournalRequest.CopyTarget();
        t1.setTeachingAssignmentId(102L);
        t1.setLessonDate(LocalDate.of(2026, 4, 11));
        CopyLessonJournalRequest.CopyTarget t2 = new CopyLessonJournalRequest.CopyTarget();
        t2.setTeachingAssignmentId(102L);
        t2.setLessonDate(LocalDate.of(2026, 4, 12));

        CopyLessonJournalRequest copyReq = new CopyLessonJournalRequest();
        copyReq.setTargets(List.of(t1, t2));
        copyReq.setSkipConflicts(false);

        CopyLessonJournalPreviewResponse preview = service.previewCopy(50L, copyReq, teacherUser);
        assertEquals(LessonJournalStatus.DRAFT, preview.targetStatus());
        assertEquals(1, preview.eligibleTargets().size());
        assertEquals(1, preview.conflicts().size());
        assertFalse(preview.canApply());

        assertThrows(DuplicateResourceException.class, () -> service.applyCopy(50L, copyReq, teacherUser));
        verify(journalRepository, never()).saveAndFlush(any());

        copyReq.setSkipConflicts(true);
        assertTrue(service.previewCopy(50L, copyReq, teacherUser).canApply());
    }

    private TeachingAssignment buildAssignment(Long id, Teacher t, Classroom c, Subject s, AcademicPeriod p) {
        TeachingAssignment ta = new TeachingAssignment();
        ta.setId(id);
        ta.setTeacher(t);
        ta.setClassroom(c);
        ta.setSubject(s);
        ta.setAcademicPeriod(p);
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        return ta;
    }
}
