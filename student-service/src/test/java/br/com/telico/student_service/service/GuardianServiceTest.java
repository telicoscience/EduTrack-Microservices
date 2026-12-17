package br.com.telico.student_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.student_service.dto.GuardianRequest;
import br.com.telico.student_service.dto.GuardianResponse;
import br.com.telico.student_service.exception.DuplicateResourceException;
import br.com.telico.student_service.exception.ResourceNotFoundException;
import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.repository.GuardianRepository;

public class GuardianServiceTest {

    @Test
    void shouldCreateGuardianWithNormalizedEmail() {
        GuardianRepository repository = Mockito.mock(GuardianRepository.class);
        GuardianService service = new GuardianService(repository);

        when(repository.existsByEmailIgnoreCase("maria@family.example")).thenReturn(false);
        when(repository.save(any(Guardian.class))).thenAnswer(inv -> {
            Guardian g = inv.getArgument(0);
            g.setId(1L);
            return g;
        });

        GuardianRequest request = new GuardianRequest();
        request.setName(" Maria Silva ");
        request.setEmail(" MARIA@FAMILY.EXAMPLE ");
        request.setPhone("11999990000");

        GuardianResponse response = service.create(request);

        assertEquals(1L, response.id());
        assertEquals("Maria Silva", response.name());
        assertEquals("maria@family.example", response.email());
        assertTrue(response.active());
    }

    @Test
    void shouldRejectDuplicateGuardianEmail() {
        GuardianRepository repository = Mockito.mock(GuardianRepository.class);
        GuardianService service = new GuardianService(repository);

        when(repository.existsByEmailIgnoreCase("maria@family.example")).thenReturn(true);

        GuardianRequest request = new GuardianRequest();
        request.setName("Maria");
        request.setEmail("maria@family.example");

        assertThrows(DuplicateResourceException.class, () -> service.create(request));
    }

    @Test
    void shouldDeactivateGuardianPreservingAuditRecord() {
        GuardianRepository repository = Mockito.mock(GuardianRepository.class);
        GuardianService service = new GuardianService(repository);

        Guardian guardian = new Guardian(1L, "Maria", "maria@family.example", null, null, null, true, Instant.now());
        when(repository.findById(1L)).thenReturn(Optional.of(guardian));
        when(repository.save(any(Guardian.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(1L);

        assertFalse(guardian.getActive());
        verify(repository).save(guardian);
    }

    @Test
    void shouldThrowNotFoundWhenGuardianMissing() {
        GuardianRepository repository = Mockito.mock(GuardianRepository.class);
        GuardianService service = new GuardianService(repository);

        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.findById(999L));
    }
}
