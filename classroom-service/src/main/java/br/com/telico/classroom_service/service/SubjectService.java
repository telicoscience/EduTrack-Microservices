package br.com.telico.classroom_service.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.SubjectRequest;
import br.com.telico.classroom_service.dto.SubjectResponse;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.repository.SubjectRepository;

@Service
public class SubjectService {

    private final SubjectRepository subjectRepository;

    public SubjectService(SubjectRepository subjectRepository) {
        this.subjectRepository = subjectRepository;
    }

    public List<SubjectResponse> findAll(boolean activeOnly) {
        List<Subject> subjects = activeOnly ? subjectRepository.findByActiveTrue() : subjectRepository.findAll();
        return subjects.stream().map(SubjectResponse::from).toList();
    }

    public SubjectResponse findById(Long id) {
        return SubjectResponse.from(findEntityById(id));
    }

    public Subject findEntityById(Long id) {
        return subjectRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", id));
    }

    @Transactional
    public SubjectResponse create(SubjectRequest request) {
        String normalizedCode = normalizeCode(request.getCode());
        if (subjectRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Subject already exists with code: " + normalizedCode);
        }

        Subject subject = new Subject();
        subject.setCode(normalizedCode);
        subject.setName(request.getName().trim());
        subject.setDescription(trimToNull(request.getDescription()));
        subject.setWorkloadHours(request.getWorkloadHours());
        subject.setActive(request.getActive() != null ? request.getActive() : true);

        return SubjectResponse.from(subjectRepository.save(subject));
    }

    @Transactional
    public SubjectResponse update(Long id, SubjectRequest request) {
        Subject subject = findEntityById(id);
        String normalizedCode = normalizeCode(request.getCode());

        subjectRepository.findByCodeIgnoreCase(normalizedCode)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Subject already exists with code: " + normalizedCode);
                });

        subject.setCode(normalizedCode);
        subject.setName(request.getName().trim());
        subject.setDescription(trimToNull(request.getDescription()));
        subject.setWorkloadHours(request.getWorkloadHours());
        if (request.getActive() != null) {
            subject.setActive(request.getActive());
        }

        return SubjectResponse.from(subjectRepository.save(subject));
    }

    @Transactional
    public void deactivate(Long id) {
        Subject subject = findEntityById(id);
        subject.setActive(false);
        subjectRepository.save(subject);
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
