package br.com.telico.classroom_service.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.AcademicPeriodRequest;
import br.com.telico.classroom_service.dto.AcademicPeriodResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@Service
public class AcademicPeriodService {

    private final AcademicPeriodRepository academicPeriodRepository;
    private final TeachingAssignmentRepository teachingAssignmentRepository;

    public AcademicPeriodService(
            AcademicPeriodRepository academicPeriodRepository,
            TeachingAssignmentRepository teachingAssignmentRepository
    ) {
        this.academicPeriodRepository = academicPeriodRepository;
        this.teachingAssignmentRepository = teachingAssignmentRepository;
    }

    public List<AcademicPeriodResponse> findAll(Integer schoolYear, AcademicPeriodStatus status) {
        List<AcademicPeriod> periods;
        if (schoolYear != null && status != null) {
            periods = academicPeriodRepository.findBySchoolYearAndStatus(schoolYear, status);
        } else if (schoolYear != null) {
            periods = academicPeriodRepository.findBySchoolYear(schoolYear);
        } else if (status != null) {
            periods = academicPeriodRepository.findByStatus(status);
        } else {
            periods = academicPeriodRepository.findAll();
        }
        return periods.stream().map(AcademicPeriodResponse::from).toList();
    }

    public AcademicPeriodResponse findById(Long id) {
        return AcademicPeriodResponse.from(findEntityById(id));
    }

    public AcademicPeriod findEntityById(Long id) {
        return academicPeriodRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AcademicPeriod", id));
    }

    @Transactional
    public AcademicPeriodResponse create(AcademicPeriodRequest request) {
        validateDateRange(request.getStartDate(), request.getEndDate());
        String normalizedCode = normalizeCode(request.getCode());
        if (academicPeriodRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Academic period already exists with code: " + normalizedCode);
        }

        AcademicPeriod period = new AcademicPeriod();
        period.setCode(normalizedCode);
        period.setName(request.getName().trim());
        period.setSchoolYear(request.getSchoolYear());
        period.setPeriodType(request.getPeriodType());
        period.setStartDate(request.getStartDate());
        period.setEndDate(request.getEndDate());
        period.setStatus(request.getStatus() != null ? request.getStatus() : AcademicPeriodStatus.PLANNED);
        period.setSchoolCode(trimToNull(request.getSchoolCode()));

        return AcademicPeriodResponse.from(academicPeriodRepository.save(period));
    }

    @Transactional
    public AcademicPeriodResponse update(Long id, AcademicPeriodRequest request) {
        AcademicPeriod period = findEntityById(id);
        if (period.getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Closed academic periods cannot be modified");
        }
        validateDateRange(request.getStartDate(), request.getEndDate());
        if (teachingAssignmentRepository.existsActiveOutsideDateRange(
                id, TeachingAssignmentStatus.ACTIVE, request.getStartDate(), request.getEndDate())) {
            throw new BusinessRuleException(
                    "Cannot update academic period dates because active teaching assignments fall outside the new range"
            );
        }

        String normalizedCode = normalizeCode(request.getCode());
        academicPeriodRepository.findByCodeIgnoreCase(normalizedCode)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Academic period already exists with code: " + normalizedCode);
                });

        period.setCode(normalizedCode);
        period.setName(request.getName().trim());
        period.setSchoolYear(request.getSchoolYear());
        period.setPeriodType(request.getPeriodType());
        period.setStartDate(request.getStartDate());
        period.setEndDate(request.getEndDate());
        if (request.getStatus() != null) {
            validateStatusTransition(period.getStatus(), request.getStatus());
            period.setStatus(request.getStatus());
        }
        period.setSchoolCode(trimToNull(request.getSchoolCode()));

        return AcademicPeriodResponse.from(academicPeriodRepository.save(period));
    }

    @Transactional
    public AcademicPeriodResponse updateStatus(Long id, AcademicPeriodStatus targetStatus) {
        AcademicPeriod period = findEntityById(id);
        validateStatusTransition(period.getStatus(), targetStatus);
        period.setStatus(targetStatus);
        return AcademicPeriodResponse.from(academicPeriodRepository.save(period));
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (!startDate.isBefore(endDate)) {
            throw new BusinessRuleException("Academic period startDate must be before endDate");
        }
    }

    private void validateStatusTransition(AcademicPeriodStatus current, AcademicPeriodStatus target) {
        if (current == target) {
            return;
        }
        if (current == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Closed academic periods cannot transition back to " + target);
        }
        if (current == AcademicPeriodStatus.ACTIVE && target == AcademicPeriodStatus.PLANNED) {
            throw new BusinessRuleException("Active academic periods cannot revert to PLANNED");
        }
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
