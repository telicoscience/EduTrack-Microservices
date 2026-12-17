package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.classroom_service.dto.SubjectRequest;
import br.com.telico.classroom_service.dto.SubjectResponse;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.repository.SubjectRepository;

public class SubjectServiceTest {

    @Test
    void shouldCreateSubjectWithNormalizedCode() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        when(repository.existsByCodeIgnoreCase("MAT-101")).thenReturn(false);
        when(repository.save(any(Subject.class))).thenAnswer(inv -> {
            Subject s = inv.getArgument(0);
            s.setId(1L);
            return s;
        });

        SubjectRequest request = buildRequest("  mat-101 ", " Mathematics ", 80);
        SubjectResponse response = service.create(request);

        assertEquals(1L, response.id());
        assertEquals("MAT-101", response.code());
        assertEquals("Mathematics", response.name());
        assertEquals(80, response.workloadHours());
        assertTrue(response.active());
    }

    @Test
    void shouldRejectDuplicateSubjectCodeOnCreate() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        when(repository.existsByCodeIgnoreCase("MAT-101")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest("mat-101", "Math", 60)));
    }

    @Test
    void shouldRejectDuplicateSubjectCodeOnUpdate() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        Subject current = new Subject(1L, "MAT-101", "Mathematics", null, 80, true);
        Subject other = new Subject(2L, "POR-101", "Portuguese", null, 80, true);

        when(repository.findById(1L)).thenReturn(Optional.of(current));
        when(repository.findByCodeIgnoreCase("POR-101")).thenReturn(Optional.of(other));

        assertThrows(DuplicateResourceException.class, () -> service.update(1L, buildRequest("por-101", "Math", 80)));
    }

    @Test
    void shouldDeactivateSubjectPreservingRecord() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        Subject subject = new Subject(1L, "HIS-101", "History", null, 40, true);
        when(repository.findById(1L)).thenReturn(Optional.of(subject));
        when(repository.save(any(Subject.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(1L);

        assertFalse(subject.getActive());
        verify(repository).save(subject);
    }

    @Test
    void shouldThrowNotFoundForMissingSubject() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.findById(999L));
    }

    @Test
    void shouldListOnlyActiveSubjectsWhenRequested() {
        SubjectRepository repository = Mockito.mock(SubjectRepository.class);
        SubjectService service = new SubjectService(repository);

        when(repository.findByActiveTrue()).thenReturn(List.of(
                new Subject(1L, "MAT-101", "Mathematics", null, 80, true)
        ));

        List<SubjectResponse> results = service.findAll(true);

        assertEquals(1, results.size());
        assertEquals("MAT-101", results.get(0).code());
    }

    private SubjectRequest buildRequest(String code, String name, Integer workloadHours) {
        SubjectRequest request = new SubjectRequest();
        request.setCode(code);
        request.setName(name);
        request.setWorkloadHours(workloadHours);
        return request;
    }
}
