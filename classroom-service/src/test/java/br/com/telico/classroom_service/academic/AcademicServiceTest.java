package br.com.telico.classroom_service.academic;

import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.*;

class AcademicServiceTest {
    private final ClassroomRepository classrooms = mock(ClassroomRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final StudentDirectory students = mock(StudentDirectory.class);
    private final AcademicService service = new AcademicService(classrooms, mock(SubjectRepository.class),
            mock(AcademicPeriodRepository.class), mock(TeachingAssignmentRepository.class), enrollments, students);
    private final Classroom classroom = new Classroom(1L, "A", "6th", 2026, "Morning", 1);
    private final LocalDate start = LocalDate.of(2026, 2, 5);

    @Test
    void doesNotWriteWhenStudentVerificationFails() {
        doThrow(new ResponseStatusException(SERVICE_UNAVAILABLE)).when(students).requireStudent(3L);
        var error = assertThrows(ResponseStatusException.class, () -> service.enroll(1L, 3L, start));
        assertEquals(SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(enrollments);
    }

    @Test
    void rejectsDuplicateMembershipEvenWithSpareCapacity() {
        when(classrooms.findForUpdateById(1L)).thenReturn(Optional.of(classroom));
        when(enrollments.findFirstByClassroomIdAndStudentIdOrderByIdDesc(1L, 3L))
                .thenReturn(Optional.of(new Enrollment(classroom, 3L, start)));
        var error = assertThrows(ResponseStatusException.class, () -> service.enroll(1L, 3L, start.plusDays(1)));
        assertEquals(CONFLICT, error.getStatusCode());
        verify(enrollments, never()).save(any());
    }

    @Test
    void withdrawalPreservesStartAndStudentId() {
        var enrollment = new Enrollment(classroom, 3L, start);
        when(classrooms.findForUpdateById(1L)).thenReturn(Optional.of(classroom));
        when(enrollments.findFirstByClassroomIdAndStudentIdOrderByIdDesc(1L, 3L)).thenReturn(Optional.of(enrollment));
        service.withdraw(1L, 3L, start.plusDays(5));
        assertEquals(3L, enrollment.view().studentId());
        assertEquals(start, enrollment.enrolledOn());
        assertEquals(start.plusDays(5), enrollment.endedOn());
        verify(enrollments, never()).delete(any(Enrollment.class));
    }
}
