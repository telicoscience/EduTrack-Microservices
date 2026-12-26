package br.com.telico.student_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.telico.student_service.dto.CreateGuardianRelationshipRequest;
import br.com.telico.student_service.dto.GuardianRelationshipResponse;
import br.com.telico.student_service.dto.RevokeGuardianRelationshipRequest;
import br.com.telico.student_service.exception.BusinessRuleException;
import br.com.telico.student_service.exception.DuplicateResourceException;
import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.model.GuardianAccessScope;
import br.com.telico.student_service.model.GuardianRelationshipType;
import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.RelationshipStatus;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;

public class GuardianRelationshipServiceTest {

    private GuardianStudentRelationshipRepository relationshipRepository;
    private GuardianService guardianService;
    private StudentService studentService;
    private GuardianRelationshipService service;

    private Guardian guardian;
    private Student student;

    @BeforeEach
    void setUp() {
        relationshipRepository = Mockito.mock(GuardianStudentRelationshipRepository.class);
        guardianService = Mockito.mock(GuardianService.class);
        studentService = Mockito.mock(StudentService.class);
        service = new GuardianRelationshipService(relationshipRepository, guardianService, studentService);

        guardian = new Guardian(1L, "Maria Silva", "maria@family.example", "11999990000", null, null, true, Instant.now());
        student = new Student(10L, "Lucas Silva");

        when(guardianService.findEntityById(1L)).thenReturn(guardian);
        when(studentService.findById(10L)).thenReturn(student);
    }

    @Test
    void shouldCreateActiveRelationshipWithDefaultReadOnlyScope() {
        when(relationshipRepository.existsByGuardianIdAndStudentIdAndStatus(1L, 10L, RelationshipStatus.ACTIVE))
                .thenReturn(false);
        when(relationshipRepository.saveAndFlush(any(GuardianStudentRelationship.class))).thenAnswer(inv -> {
            GuardianStudentRelationship r = inv.getArgument(0);
            r.setId(5L);
            return r;
        });

        CreateGuardianRelationshipRequest request = buildRequest(1L, 10L);
        GuardianRelationshipResponse response = service.create(request);

        assertEquals(5L, response.id());
        assertEquals(GuardianRelationshipType.MOTHER, response.relationshipType());
        assertEquals(GuardianAccessScope.READ_ONLY_REPORT_CARD, response.accessScope());
        assertEquals(RelationshipStatus.ACTIVE, response.status());
    }

    @Test
    void shouldRejectDuplicateActiveRelationship() {
        when(relationshipRepository.existsByGuardianIdAndStudentIdAndStatus(1L, 10L, RelationshipStatus.ACTIVE))
                .thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.create(buildRequest(1L, 10L)));
    }

    @Test
    void shouldRejectInactiveGuardian() {
        guardian.setActive(false);
        assertThrows(BusinessRuleException.class, () -> service.create(buildRequest(1L, 10L)));
    }

    @Test
    void shouldRevokeRelationshipAndPreventDoubleRevocation() {
        GuardianStudentRelationship relationship = new GuardianStudentRelationship(
                5L, student, guardian, GuardianRelationshipType.MOTHER, true,
                GuardianAccessScope.READ_ONLY_REPORT_CARD, RelationshipStatus.ACTIVE,
                LocalDate.of(2026, 2, 1), null, null, Instant.now()
        );
        when(relationshipRepository.findById(5L)).thenReturn(Optional.of(relationship));
        when(relationshipRepository.saveAndFlush(any(GuardianStudentRelationship.class))).thenAnswer(inv -> inv.getArgument(0));

        RevokeGuardianRelationshipRequest revokeRequest = new RevokeGuardianRelationshipRequest();
        revokeRequest.setReason("Custody update");

        GuardianRelationshipResponse revoked = service.revoke(5L, revokeRequest);

        assertEquals(RelationshipStatus.REVOKED, revoked.status());
        assertEquals("Custody update", revoked.revocationReason());
        assertNotNull(revoked.endedAt());

        assertThrows(BusinessRuleException.class, () -> service.revoke(5L, revokeRequest));
    }

    private CreateGuardianRelationshipRequest buildRequest(Long guardianId, Long studentId) {
        CreateGuardianRelationshipRequest request = new CreateGuardianRelationshipRequest();
        request.setGuardianId(guardianId);
        request.setStudentId(studentId);
        request.setRelationshipType(GuardianRelationshipType.MOTHER);
        request.setPrimaryGuardian(true);
        return request;
    }
}
