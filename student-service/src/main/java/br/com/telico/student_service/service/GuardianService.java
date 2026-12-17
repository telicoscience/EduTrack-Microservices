package br.com.telico.student_service.service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.student_service.dto.GuardianRequest;
import br.com.telico.student_service.dto.GuardianResponse;
import br.com.telico.student_service.exception.DuplicateResourceException;
import br.com.telico.student_service.exception.ResourceNotFoundException;
import br.com.telico.student_service.model.Guardian;
import br.com.telico.student_service.repository.GuardianRepository;

@Service
public class GuardianService {

    private final GuardianRepository guardianRepository;

    public GuardianService(GuardianRepository guardianRepository) {
        this.guardianRepository = guardianRepository;
    }

    public List<GuardianResponse> findAll(boolean activeOnly) {
        List<Guardian> guardians = activeOnly ? guardianRepository.findByActiveTrue() : guardianRepository.findAll();
        return guardians.stream().map(GuardianResponse::from).toList();
    }

    public GuardianResponse findById(Long id) {
        return GuardianResponse.from(findEntityById(id));
    }

    public Guardian findEntityById(Long id) {
        return guardianRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Guardian", id));
    }

    @Transactional
    public GuardianResponse create(GuardianRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (guardianRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Guardian already exists with email: " + email);
        }

        Guardian guardian = new Guardian();
        guardian.setName(request.getName().trim());
        guardian.setEmail(email);
        guardian.setPhone(trimToNull(request.getPhone()));
        guardian.setDocumentNumber(trimToNull(request.getDocumentNumber()));
        guardian.setIdentityUserId(trimToNull(request.getIdentityUserId()));
        guardian.setActive(request.getActive() != null ? request.getActive() : true);
        guardian.setCreatedAt(Instant.now());

        return GuardianResponse.from(guardianRepository.save(guardian));
    }

    @Transactional
    public GuardianResponse update(Long id, GuardianRequest request) {
        Guardian guardian = findEntityById(id);
        String email = normalizeEmail(request.getEmail());

        guardianRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Guardian already exists with email: " + email);
                });

        guardian.setName(request.getName().trim());
        guardian.setEmail(email);
        guardian.setPhone(trimToNull(request.getPhone()));
        guardian.setDocumentNumber(trimToNull(request.getDocumentNumber()));
        guardian.setIdentityUserId(trimToNull(request.getIdentityUserId()));
        if (request.getActive() != null) {
            guardian.setActive(request.getActive());
        }

        return GuardianResponse.from(guardianRepository.save(guardian));
    }

    @Transactional
    public void deactivate(Long id) {
        Guardian guardian = findEntityById(id);
        guardian.setActive(false);
        guardianRepository.save(guardian);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
