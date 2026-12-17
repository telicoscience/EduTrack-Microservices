package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.dto.CreateEnrollmentRequest;
import br.com.telico.classroom_service.dto.EnrollmentResponse;
import br.com.telico.classroom_service.dto.TransferEnrollmentRequest;
import br.com.telico.classroom_service.dto.UpdateEnrollmentStatusRequest;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ExternalServiceUnavailableException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.repository.EnrollmentRepository;

public class EnrollmentServiceTest {

    private EnrollmentRepository enrollmentRepository;
    private ClassroomService classroomService;
    private AcademicPeriodService academicPeriodService;
    private StudentServiceClient studentServiceClient;
    private EnrollmentService service;

    private Classroom classroomA;
    private Classroom classroomB;
    private AcademicPeriod activePeriod;

    @BeforeEach
    void setUp() {
        enrollmentRepository = Mockito.mock(EnrollmentRepository.class);
        classroomService = Mockito.mock(ClassroomService.class);
        academicPeriodService = Mockito.mock(AcademicPeriodService.class);
        studentServiceClient = Mockito.mock(StudentServiceClient.class);
        service = new EnrollmentService(
                enrollmentRepository, classroomService, academicPeriodService, studentServiceClient
        );

        classroomA = new Classroom(1L, "A", "8th Grade", 2026, "Morning", 2);
        classroomB = new Classroom(2L, "B", "8th Grade", 2026, "Afternoon", 30);
        activePeriod = new AcademicPeriod(
                10L, "2026-ANNUAL", "2026 Year", 2026, AcademicPeriodType.ANNUAL,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 15), AcademicPeriodStatus.ACTIVE, "SCH-01"
        );

        when(classroomService.findById(1L)).thenReturn(classroomA);
        when(classroomService.findById(2L)).thenReturn(classroomB);
        when(classroomService.findByIdForUpdate(1L)).thenReturn(classroomA);
        when(classroomService.findByIdForUpdate(2L)).thenReturn(classroomB);
        when(academicPeriodService.findEntityById(10L)).thenReturn(activePeriod);
    }

    @Test
    void shouldCreateEnrollmentAfterValidatingStudent() {
        when(enrollmentRepository.existsByStudentIdAndAcademicPeriodIdAndStatus(100L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);
        when(enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(1L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(1L);
        when(enrollmentRepository.saveAndFlush(any(Enrollment.class))).thenAnswer(inv -> {
            Enrollment e = inv.getArgument(0);
            e.setId(50L);
            return e;
        });

        EnrollmentResponse response = service.create(buildRequest(100L, 1L, 10L));

        verify(studentServiceClient).verifyStudentExists(100L);
        assertEquals(50L, response.id());
        assertEquals(100L, response.studentId());
        assertEquals(EnrollmentStatus.ACTIVE, response.status());
    }

    @Test
    void shouldPropagateStudentNotFoundFromStudentService() {
        doThrow(new ResourceNotFoundException("Student", 999L))
                .when(studentServiceClient).verifyStudentExists(999L);

        assertThrows(ResourceNotFoundException.class, () -> service.create(buildRequest(999L, 1L, 10L)));
    }

    @Test
    void shouldPropagateServiceUnavailableWhenStudentServiceDown() {
        doThrow(new ExternalServiceUnavailableException("student-service down"))
                .when(studentServiceClient).verifyStudentExists(100L);

        assertThrows(ExternalServiceUnavailableException.class, () -> service.create(buildRequest(100L, 1L, 10L)));
    }

    @Test
    void shouldRejectDuplicateActiveEnrollmentInSamePeriod() {
        when(enrollmentRepository.existsByStudentIdAndAcademicPeriodIdAndStatus(100L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest(100L, 1L, 10L)));
    }

    @Test
    void shouldRejectEnrollmentWhenClassroomCapacityReached() {
        when(enrollmentRepository.existsByStudentIdAndAcademicPeriodIdAndStatus(100L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);
        when(enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(1L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(2L);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest(100L, 1L, 10L)));
    }

    @Test
    void shouldRejectEnrollmentInClosedPeriod() {
        activePeriod.setStatus(AcademicPeriodStatus.CLOSED);
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest(100L, 1L, 10L)));
    }

    @Test
    void shouldPreventChangingTerminalEnrollmentStatus() {
        Enrollment completed = new Enrollment(
                50L, 100L, classroomA, activePeriod, LocalDate.of(2026, 2, 5),
                EnrollmentStatus.COMPLETED, Instant.now(), "Year completed"
        );
        when(enrollmentRepository.findById(50L)).thenReturn(Optional.of(completed));

        UpdateEnrollmentStatusRequest request = new UpdateEnrollmentStatusRequest();
        request.setStatus(EnrollmentStatus.CANCELLED);
        request.setReason("Retry");

        assertThrows(BusinessRuleException.class, () -> service.updateStatus(50L, request));
    }

    @Test
    void shouldTransferEnrollmentPreservingOldRecordAsTransferred() {
        Enrollment active = new Enrollment(
                50L, 100L, classroomA, activePeriod, LocalDate.of(2026, 2, 5),
                EnrollmentStatus.ACTIVE, Instant.now(), "Initial"
        );
        when(enrollmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(2L, 10L, EnrollmentStatus.ACTIVE))
                .thenReturn(5L);
        when(enrollmentRepository.saveAndFlush(any(Enrollment.class))).thenAnswer(inv -> {
            Enrollment e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(51L);
            }
            return e;
        });

        TransferEnrollmentRequest request = new TransferEnrollmentRequest();
        request.setTargetClassroomId(2L);
        request.setReason("Shift change");

        EnrollmentResponse transferred = service.transfer(50L, request);

        assertEquals(EnrollmentStatus.TRANSFERRED, active.getStatus());
        assertEquals(51L, transferred.id());
        assertEquals(2L, transferred.classroomId());
        assertEquals(EnrollmentStatus.ACTIVE, transferred.status());
    }

    private CreateEnrollmentRequest buildRequest(Long studentId, Long classroomId, Long periodId) {
        CreateEnrollmentRequest request = new CreateEnrollmentRequest();
        request.setStudentId(studentId);
        request.setClassroomId(classroomId);
        request.setAcademicPeriodId(periodId);
        request.setEnrollmentDate(LocalDate.of(2026, 2, 5));
        return request;
    }
}
