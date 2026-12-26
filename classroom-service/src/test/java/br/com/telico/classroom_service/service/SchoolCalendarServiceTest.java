package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.telico.classroom_service.dto.BatchMakeUpPreviewResponse;
import br.com.telico.classroom_service.dto.BatchMakeUpRequest;
import br.com.telico.classroom_service.dto.CalendarEventRequest;
import br.com.telico.classroom_service.dto.CalendarEventResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;

class SchoolCalendarServiceTest {

    private SchoolCalendarEventRepository calendarEventRepository;
    private AcademicPeriodRepository academicPeriodRepository;
    private ClassroomRepository classroomRepository;
    private SchoolCalendarService service;

    private AcademicPeriod activePeriod;
    private Classroom classA;
    private Classroom classB;

    @BeforeEach
    void setUp() {
        calendarEventRepository = mock(SchoolCalendarEventRepository.class);
        academicPeriodRepository = mock(AcademicPeriodRepository.class);
        classroomRepository = mock(ClassroomRepository.class);
        service = new SchoolCalendarService(calendarEventRepository, academicPeriodRepository, classroomRepository);

        activePeriod = new AcademicPeriod(
                10L, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "NORTH"
        );
        classA = new Classroom(1L, "A", "8th Grade", 2026, "Morning", 30);
        classA.setSchoolCode("NORTH");
        classB = new Classroom(2L, "B", "8th Grade", 2026, "Afternoon", 30);
        classB.setSchoolCode("NORTH");
    }

    @Test
    void rejectsMakeUpSaturdayOnWeekdayAndHolidayWithTeachingPeriods() {
        when(academicPeriodRepository.findById(10L)).thenReturn(Optional.of(activePeriod));

        CalendarEventRequest weekdaySaturday = new CalendarEventRequest();
        weekdaySaturday.setAcademicPeriodId(10L);
        weekdaySaturday.setEventDate(LocalDate.of(2026, 4, 15)); // Wednesday
        weekdaySaturday.setEventType(SchoolCalendarEventType.MAKE_UP_SATURDAY);
        weekdaySaturday.setTitle("Invalid Saturday");
        weekdaySaturday.setTeachingPeriods(4);

        assertThrows(BusinessRuleException.class, () -> service.createEvent(weekdaySaturday));

        CalendarEventRequest badHoliday = new CalendarEventRequest();
        badHoliday.setAcademicPeriodId(10L);
        badHoliday.setEventDate(LocalDate.of(2026, 4, 21));
        badHoliday.setEventType(SchoolCalendarEventType.HOLIDAY);
        badHoliday.setTitle("Tiradentes");
        badHoliday.setTeachingPeriods(2);

        assertThrows(BusinessRuleException.class, () -> service.createEvent(badHoliday));
    }

    @Test
    void rejectsEventsOutsidePeriodRangeOrInClosedPeriod() {
        AcademicPeriod closedPeriod = new AcademicPeriod(
                11L, "2025-S2", "2nd Semester", 2025, AcademicPeriodType.SEMESTER,
                LocalDate.of(2025, 8, 1), LocalDate.of(2025, 12, 20), AcademicPeriodStatus.CLOSED, "NORTH"
        );
        when(academicPeriodRepository.findById(11L)).thenReturn(Optional.of(closedPeriod));
        when(academicPeriodRepository.findById(10L)).thenReturn(Optional.of(activePeriod));

        CalendarEventRequest closedReq = new CalendarEventRequest();
        closedReq.setAcademicPeriodId(11L);
        closedReq.setEventDate(LocalDate.of(2025, 10, 10));
        closedReq.setEventType(SchoolCalendarEventType.HOLIDAY);
        closedReq.setTitle("Closed Period Event");
        closedReq.setTeachingPeriods(0);
        assertThrows(BusinessRuleException.class, () -> service.createEvent(closedReq));

        CalendarEventRequest outOfRange = new CalendarEventRequest();
        outOfRange.setAcademicPeriodId(10L);
        outOfRange.setEventDate(LocalDate.of(2026, 7, 15));
        outOfRange.setEventType(SchoolCalendarEventType.HOLIDAY);
        outOfRange.setTitle("Out of Range");
        outOfRange.setTeachingPeriods(0);
        assertThrows(BusinessRuleException.class, () -> service.createEvent(outOfRange));
    }

    @Test
    void createsValidEventAndMarksNonAttendanceAndNonLessonJournalFlags() {
        when(academicPeriodRepository.findById(10L)).thenReturn(Optional.of(activePeriod));
        when(classroomRepository.findById(1L)).thenReturn(Optional.of(classA));
        when(calendarEventRepository.existsByActiveScopeKey(any())).thenReturn(false);
        when(calendarEventRepository.save(any(SchoolCalendarEvent.class))).thenAnswer(inv -> {
            SchoolCalendarEvent e = inv.getArgument(0);
            e.setId(99L);
            return e;
        });

        CalendarEventRequest req = new CalendarEventRequest();
        req.setAcademicPeriodId(10L);
        req.setClassroomId(1L);
        req.setEventDate(LocalDate.of(2026, 4, 18)); // Saturday
        req.setEventType(SchoolCalendarEventType.MAKE_UP_SATURDAY);
        req.setTitle("Saturday Make-Up");
        req.setTeachingPeriods(4);

        CalendarEventResponse created = service.createEvent(req);
        assertEquals(99L, created.id());
        assertEquals("CLASSROOM", created.scope());
        assertEquals(4, created.teachingPeriods());
        assertFalse(created.countsAsAttendance());
        assertFalse(created.countsAsLessonJournal());
    }

    @Test
    void previewsBatchMakeUpConflictsAndBlocksPartialWritesWhenSkipConflictsFalse() {
        when(academicPeriodRepository.findById(10L)).thenReturn(Optional.of(activePeriod));
        when(classroomRepository.findById(1L)).thenReturn(Optional.of(classA));
        when(classroomRepository.findById(2L)).thenReturn(Optional.of(classB));
        when(calendarEventRepository.findAllByOrderByEventDateAscIdAsc()).thenReturn(List.of());

        String dupKey = SchoolCalendarEvent.buildActiveScopeKey(
                10L, 2L, "NORTH", LocalDate.of(2026, 4, 18), SchoolCalendarEventType.MAKE_UP_SATURDAY);
        when(calendarEventRepository.existsByActiveScopeKey(dupKey)).thenReturn(true);

        BatchMakeUpRequest batch = new BatchMakeUpRequest();
        batch.setAcademicPeriodId(10L);
        batch.setEventDate(LocalDate.of(2026, 4, 18)); // Saturday
        batch.setEventType(SchoolCalendarEventType.MAKE_UP_SATURDAY);
        batch.setTitle("Instructional Saturday #1");
        batch.setTeachingPeriods(4);
        batch.setClassroomIds(List.of(1L, 2L));
        batch.setSkipConflicts(false);

        BatchMakeUpPreviewResponse preview = service.previewBatchMakeUp(batch);
        assertEquals(1, preview.eligibleTargets().size());
        assertEquals(1, preview.conflicts().size());
        assertFalse(preview.canApply());

        assertThrows(DuplicateResourceException.class, () -> service.applyBatchMakeUp(batch));
        verify(calendarEventRepository, never()).save(any());

        batch.setSkipConflicts(true);
        assertTrue(service.previewBatchMakeUp(batch).canApply());
    }
}
