package br.com.telico.classroom_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.classroom_service.dto.TeacherRequest;
import br.com.telico.classroom_service.dto.TeacherResponse;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.repository.TeacherRepository;

public class TeacherServiceTest {

    @Test
    void shouldCreateTeacherWithNormalizedCodeAndEmail() {
        TeacherRepository repository = Mockito.mock(TeacherRepository.class);
        TeacherService service = new TeacherService(repository);

        when(repository.existsByEmployeeCodeIgnoreCase("PROF-001")).thenReturn(false);
        when(repository.existsByEmailIgnoreCase("ana.lima@school.example")).thenReturn(false);
        when(repository.save(any(Teacher.class))).thenAnswer(inv -> {
            Teacher t = inv.getArgument(0);
            t.setId(1L);
            return t;
        });

        TeacherRequest request = buildRequest(" prof-001 ", "Ana Lima", " ANA.LIMA@SCHOOL.EXAMPLE ");
        TeacherResponse response = service.create(request);

        assertEquals(1L, response.id());
        assertEquals("PROF-001", response.employeeCode());
        assertEquals("ana.lima@school.example", response.email());
        assertTrue(response.active());
    }

    @Test
    void shouldRejectDuplicateEmployeeCode() {
        TeacherRepository repository = Mockito.mock(TeacherRepository.class);
        TeacherService service = new TeacherService(repository);

        when(repository.existsByEmployeeCodeIgnoreCase("PROF-001")).thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> service.create(buildRequest("prof-001", "Ana", "ana@school.example"))
        );
    }

    @Test
    void shouldRejectDuplicateEmail() {
        TeacherRepository repository = Mockito.mock(TeacherRepository.class);
        TeacherService service = new TeacherService(repository);

        when(repository.existsByEmployeeCodeIgnoreCase("PROF-002")).thenReturn(false);
        when(repository.existsByEmailIgnoreCase("ana@school.example")).thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> service.create(buildRequest("prof-002", "Ana", "ana@school.example"))
        );
    }

    @Test
    void shouldDeactivateTeacherWithoutDeletingRecord() {
        TeacherRepository repository = Mockito.mock(TeacherRepository.class);
        TeacherService service = new TeacherService(repository);

        Teacher teacher = new Teacher(1L, "PROF-001", "Ana", "ana@school.example", "Math", null, true);
        when(repository.findById(1L)).thenReturn(Optional.of(teacher));
        when(repository.save(any(Teacher.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(1L);

        assertFalse(teacher.getActive());
        verify(repository).save(teacher);
    }

    private TeacherRequest buildRequest(String code, String name, String email) {
        TeacherRequest request = new TeacherRequest();
        request.setEmployeeCode(code);
        request.setName(name);
        request.setEmail(email);
        request.setSpecialization("Mathematics");
        return request;
    }
}
