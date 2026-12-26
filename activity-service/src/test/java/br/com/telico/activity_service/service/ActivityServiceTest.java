package br.com.telico.activity_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.activity_service.client.ClassroomServiceClient;
import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.ClassroomSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.dto.ActivityRequest;
import br.com.telico.activity_service.dto.ActivityResponse;
import br.com.telico.activity_service.exception.BusinessRuleException;
import br.com.telico.activity_service.exception.DuplicateResourceException;
import br.com.telico.activity_service.model.Activity;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;
import br.com.telico.activity_service.repository.ActivityRepository;

public class ActivityServiceTest {

    private ActivityRepository activityRepository;
    private ClassroomServiceClient classroomServiceClient;
    private ActivityService service;

    @BeforeEach
    void setUp() {
        activityRepository = Mockito.mock(ActivityRepository.class);
        classroomServiceClient = Mockito.mock(ClassroomServiceClient.class);
        service = new ActivityService(activityRepository, classroomServiceClient);

        when(classroomServiceClient.getClassroom(1L)).thenReturn(
                new ClassroomSummary(1L, "A", "8th Grade", 2026, "Morning", "SCH-01")
        );
        when(classroomServiceClient.getSubject(2L)).thenReturn(
                new SubjectSummary(2L, "MAT-101", "Mathematics", true)
        );
        when(classroomServiceClient.getAcademicPeriod(3L)).thenReturn(
                new AcademicPeriodSummary(
                        3L, "2026-S1", "1st Semester", 2026,
                        LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), "ACTIVE"
                )
        );
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "ACTIVE")
        );
    }

    @Test
    void shouldCreateActivityWithDefaultDraftStatusAndUnitWeight() {
        when(activityRepository.existsByActiveActivityKey(any())).thenReturn(false);
        when(activityRepository.saveAndFlush(any(Activity.class))).thenAnswer(inv -> {
            Activity a = inv.getArgument(0);
            a.setId(50L);
            return a;
        });

        ActivityResponse response = service.create(buildRequest("Prova 1", LocalDate.of(2026, 3, 15)));

        assertEquals(50L, response.id());
        assertEquals(ActivityStatus.DRAFT, response.status());
        assertEquals(BigDecimal.ONE, response.weight());
        assertEquals(ActivityType.EXAM, response.type());
        assertEquals(4L, response.teachingAssignmentId());
    }

    @Test
    void shouldRejectInactiveSubject() {
        when(classroomServiceClient.getSubject(2L)).thenReturn(
                new SubjectSummary(2L, "MAT-101", "Mathematics", false)
        );

        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2026, 3, 15))));
    }

    @Test
    void shouldRejectClosedAcademicPeriod() {
        when(classroomServiceClient.getAcademicPeriod(3L)).thenReturn(
                new AcademicPeriodSummary(
                        3L, "2025-S1", "Closed", 2025,
                        LocalDate.of(2025, 2, 1), LocalDate.of(2025, 6, 30), "CLOSED"
                )
        );

        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2025, 3, 15))));
    }

    @Test
    void shouldRejectDueDateOutsideAcademicPeriodRange() {
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2026, 7, 15))));
    }

    @Test
    void shouldRejectMismatchedTeachingAssignment() {
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 99L, 2L, 3L, "ACTIVE")
        );

        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2026, 3, 15))));
    }

    @Test
    void shouldRejectInactiveTeachingAssignment() {
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "INACTIVE")
        );

        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2026, 3, 15))));
    }

    @Test
    void shouldRejectDuplicateActiveActivity() {
        when(activityRepository.existsByActiveActivityKey(any())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest("Prova 1", LocalDate.of(2026, 3, 15))));
    }

    @Test
    void shouldEnforceLifecycleTransitionsAndImmutability() {
        Activity activity = new Activity();
        activity.setId(50L);
        activity.setTitle("Prova 1");
        activity.setType(ActivityType.EXAM);
        activity.setStatus(ActivityStatus.DRAFT);
        activity.setClassroomId(1L);
        activity.setSubjectId(2L);
        activity.setAcademicPeriodId(3L);
        activity.setMaxScore(new BigDecimal("10.00"));
        activity.setDueDate(LocalDate.of(2026, 3, 15));
        activity.setActiveActivityKey("1:2:3:2026-03-15:prova 1");

        when(activityRepository.findById(50L)).thenReturn(Optional.of(activity));
        when(activityRepository.saveAndFlush(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(ActivityStatus.PUBLISHED, service.updateStatus(50L, ActivityStatus.PUBLISHED).status());
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(50L, ActivityStatus.DRAFT));
        assertEquals(ActivityStatus.CLOSED, service.updateStatus(50L, ActivityStatus.CLOSED).status());
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(50L, ActivityStatus.PUBLISHED));
        assertThrows(BusinessRuleException.class, () -> service.cancel(50L));
    }

    @Test
    void shouldReleaseActiveKeyOnCancel() {
        Activity activity = new Activity();
        activity.setId(50L);
        activity.setStatus(ActivityStatus.PUBLISHED);
        activity.setActiveActivityKey("1:2:3:2026-03-15:prova 1");

        when(activityRepository.findById(50L)).thenReturn(Optional.of(activity));
        when(activityRepository.saveAndFlush(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));

        service.cancel(50L);

        assertEquals(ActivityStatus.CANCELLED, activity.getStatus());
        assertNull(activity.getActiveActivityKey());
    }

    private ActivityRequest buildRequest(String title, LocalDate dueDate) {
        ActivityRequest request = new ActivityRequest();
        request.setTitle(title);
        request.setDescription("Algebra chapters 1-3");
        request.setType(ActivityType.EXAM);
        request.setClassroomId(1L);
        request.setSubjectId(2L);
        request.setAcademicPeriodId(3L);
        request.setTeachingAssignmentId(4L);
        request.setMaxScore(new BigDecimal("10.00"));
        request.setDueDate(dueDate);
        request.setDueTime(LocalTime.of(9, 0));
        return request;
    }
}
