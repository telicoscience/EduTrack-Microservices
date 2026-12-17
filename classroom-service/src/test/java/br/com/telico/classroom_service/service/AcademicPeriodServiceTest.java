package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.classroom_service.dto.AcademicPeriodRequest;
import br.com.telico.classroom_service.dto.AcademicPeriodResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

public class AcademicPeriodServiceTest {

    private AcademicPeriodService createService(AcademicPeriodRepository repository) {
        TeachingAssignmentRepository assignmentRepository = Mockito.mock(TeachingAssignmentRepository.class);
        return new AcademicPeriodService(repository, assignmentRepository);
    }

    @Test
    void shouldCreateAcademicPeriodWithDefaultPlannedStatus() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        when(repository.existsByCodeIgnoreCase("2026-B1")).thenReturn(false);
        when(repository.save(any(AcademicPeriod.class))).thenAnswer(inv -> {
            AcademicPeriod p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });

        AcademicPeriodRequest request = buildRequest("2026-b1", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 4, 30));
        AcademicPeriodResponse response = service.create(request);

        assertEquals("2026-B1", response.code());
        assertEquals(AcademicPeriodStatus.PLANNED, response.status());
        assertEquals(2026, response.schoolYear());
    }

    @Test
    void shouldRejectInvalidDateRange() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        AcademicPeriodRequest request = buildRequest("2026-B1", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 4, 30));

        assertThrows(BusinessRuleException.class, () -> service.create(request));
    }

    @Test
    void shouldRejectEqualStartAndEndDate() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        AcademicPeriodRequest request = buildRequest("2026-B1", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 1));

        assertThrows(BusinessRuleException.class, () -> service.create(request));
    }

    @Test
    void shouldRejectDuplicateAcademicPeriodCode() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        when(repository.existsByCodeIgnoreCase("2026-B1")).thenReturn(true);

        AcademicPeriodRequest request = buildRequest("2026-B1", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 4, 30));
        assertThrows(DuplicateResourceException.class, () -> service.create(request));
    }

    @Test
    void shouldPreventModifyingClosedAcademicPeriod() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        AcademicPeriod closed = new AcademicPeriod(
                1L, "2025-ANNUAL", "2025 Year", 2025, AcademicPeriodType.ANNUAL,
                LocalDate.of(2025, 2, 1), LocalDate.of(2025, 12, 15), AcademicPeriodStatus.CLOSED, "SCH-01"
        );
        when(repository.findById(1L)).thenReturn(Optional.of(closed));

        AcademicPeriodRequest request = buildRequest("2025-ANNUAL", LocalDate.of(2025, 2, 1), LocalDate.of(2025, 12, 20));
        assertThrows(BusinessRuleException.class, () -> service.update(1L, request));
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(1L, AcademicPeriodStatus.ACTIVE));
    }

    @Test
    void shouldTransitionPlannedToActiveToClosed() {
        AcademicPeriodRepository repository = Mockito.mock(AcademicPeriodRepository.class);
        AcademicPeriodService service = createService(repository);

        AcademicPeriod period = new AcademicPeriod(
                1L, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.PLANNED, "SCH-01"
        );
        when(repository.findById(1L)).thenReturn(Optional.of(period));
        when(repository.save(any(AcademicPeriod.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(AcademicPeriodStatus.ACTIVE, service.updateStatus(1L, AcademicPeriodStatus.ACTIVE).status());
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(1L, AcademicPeriodStatus.PLANNED));
        assertEquals(AcademicPeriodStatus.CLOSED, service.updateStatus(1L, AcademicPeriodStatus.CLOSED).status());
    }

    private AcademicPeriodRequest buildRequest(String code, LocalDate start, LocalDate end) {
        AcademicPeriodRequest request = new AcademicPeriodRequest();
        request.setCode(code);
        request.setName("Bimester 1");
        request.setSchoolYear(2026);
        request.setPeriodType(AcademicPeriodType.BIMESTER);
        request.setStartDate(start);
        request.setEndDate(end);
        request.setSchoolCode("SCH-01");
        return request;
    }
}
