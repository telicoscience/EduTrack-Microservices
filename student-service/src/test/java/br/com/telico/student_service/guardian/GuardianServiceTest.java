package br.com.telico.student_service.guardian;

import br.com.telico.student_service.repository.StudentRepository;
import org.junit.jupiter.api.Test;

import static br.com.telico.student_service.guardian.GuardianService.Action.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GuardianServiceTest {
    private final GuardianLinkRepository links = mock(GuardianLinkRepository.class);
    private final GuardianService service = new GuardianService(links, mock(StudentRepository.class));

    @Test
    void limitsPublishedReportsToLinkedStudents() {
        when(links.existsByGuardianIdAndStudentId(1L, 2L)).thenReturn(true);
        assertTrue(service.allows(1L, 2L, READ_PUBLISHED_REPORT));
        assertFalse(service.allows(1L, 3L, READ_PUBLISHED_REPORT));
        assertFalse(service.allows(2L, 2L, READ_PUBLISHED_REPORT));
    }

    @Test
    void rejectsOtherActionsAndMissingIdentitiesBeforeLookingUpLinks() {
        assertFalse(service.allows(1L, 2L, READ_DRAFT));
        assertFalse(service.allows(1L, 2L, EDIT_GRADES));
        assertFalse(service.allows(1L, 2L, MANAGE_LINKS));
        assertFalse(service.allows(null, 2L, READ_PUBLISHED_REPORT));
        assertFalse(service.allows(1L, null, READ_PUBLISHED_REPORT));
        assertFalse(service.allows(1L, 2L, null));
        verifyNoInteractions(links);
    }
}
