package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.dto.GradingPolicyRequest;
import br.com.telico.grade_service.dto.GradingPolicyResponse;
import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.exception.DuplicateResourceException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;
import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.RoundingStrategy;
import br.com.telico.grade_service.model.ScaleMode;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@Service
public class GradingPolicyService {

    private final GradingPolicyRepository policyRepository;

    public GradingPolicyService(GradingPolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    public List<GradingPolicyResponse> findAll(boolean activeOnly) {
        List<GradingPolicy> policies = activeOnly ? policyRepository.findByActiveTrue() : policyRepository.findAll();
        return policies.stream().map(GradingPolicyResponse::from).toList();
    }

    public GradingPolicyResponse findById(Long id) {
        return GradingPolicyResponse.from(findEntityById(id));
    }

    public GradingPolicy findEntityById(Long id) {
        return policyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("GradingPolicy", id));
    }

    /**
     * Resolves the active policy for the given academicPeriodId, falling back to an active global
     * DEFAULT policy in the database, or a transparent built-in baseline policy if none is configured yet.
     */
    public GradingPolicy resolvePolicyForPeriod(Long academicPeriodId) {
        if (academicPeriodId != null) {
            var periodPolicy = policyRepository.findByActiveScopeKey(GradingPolicy.buildActiveScopeKey(academicPeriodId));
            if (periodPolicy.isPresent()) {
                return periodPolicy.get();
            }
        }
        return policyRepository.findByActiveScopeKey(GradingPolicy.buildActiveScopeKey(null))
                .orElseGet(this::buildFallbackPolicy);
    }

    @Transactional
    public GradingPolicyResponse create(GradingPolicyRequest request) {
        String normalizedCode = normalizeCode(request.getCode());
        if (policyRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Grading policy already exists with code: " + normalizedCode);
        }

        boolean isActive = request.getActive() == null || request.getActive();
        String scopeKey = isActive ? GradingPolicy.buildActiveScopeKey(request.getAcademicPeriodId()) : null;
        if (scopeKey != null && policyRepository.findByActiveScopeKey(scopeKey).isPresent()) {
            throw new DuplicateResourceException(
                    "An active grading policy already exists for scope " + scopeKey
                            + "; deactivate or update it first"
            );
        }

        ScaleMode scaleMode = request.getScaleMode() != null ? request.getScaleMode() : ScaleMode.POINTS;
        BigDecimal maxScore = resolveMaxScore(request.getMaxScore(), scaleMode);
        validateScaleAndPassingScore(request.getPassingScore(), maxScore, scaleMode);

        GradingPolicy policy = new GradingPolicy();
        policy.setCode(normalizedCode);
        policy.setName(request.getName().trim());
        policy.setAcademicPeriodId(request.getAcademicPeriodId());
        policy.setPassingScore(request.getPassingScore());
        policy.setMaxScore(maxScore);
        policy.setScaleMode(scaleMode);
        policy.setAverageStrategy(request.getAverageStrategy());
        policy.setRecoveryStrategy(request.getRecoveryStrategy());
        policy.setRoundingScale(request.getRoundingScale());
        policy.setRoundingStrategy(request.getRoundingStrategy());
        policy.setMissingGradeAsZero(Boolean.TRUE.equals(request.getMissingGradeAsZero()));
        policy.setActive(isActive);
        policy.setActiveScopeKey(scopeKey);
        policy.setPolicyVersion(1);
        policy.setUpdatedAt(Instant.now());

        return GradingPolicyResponse.from(policyRepository.saveAndFlush(policy));
    }

    @Transactional
    public GradingPolicyResponse update(Long id, GradingPolicyRequest request) {
        GradingPolicy policy = findEntityById(id);
        String normalizedCode = normalizeCode(request.getCode());

        policyRepository.findByCodeIgnoreCase(normalizedCode)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Grading policy already exists with code: " + normalizedCode);
                });

        boolean isActive = request.getActive() != null ? request.getActive() : Boolean.TRUE.equals(policy.getActive());
        String scopeKey = isActive ? GradingPolicy.buildActiveScopeKey(request.getAcademicPeriodId()) : null;
        if (scopeKey != null) {
            policyRepository.findByActiveScopeKey(scopeKey)
                    .filter(existing -> !existing.getId().equals(id))
                    .ifPresent(existing -> {
                        throw new DuplicateResourceException(
                                "Another active grading policy already exists for scope " + scopeKey
                        );
                    });
        }

        ScaleMode scaleMode = request.getScaleMode() != null ? request.getScaleMode() : policy.getScaleMode();
        BigDecimal maxScore = request.getMaxScore() != null
                ? resolveMaxScore(request.getMaxScore(), scaleMode)
                : (scaleMode == ScaleMode.PERCENTAGE ? new BigDecimal("100.00") : policy.getMaxScore());
        validateScaleAndPassingScore(request.getPassingScore(), maxScore, scaleMode);

        policy.setCode(normalizedCode);
        policy.setName(request.getName().trim());
        policy.setAcademicPeriodId(request.getAcademicPeriodId());
        policy.setPassingScore(request.getPassingScore());
        policy.setMaxScore(maxScore);
        policy.setScaleMode(scaleMode);
        policy.setAverageStrategy(request.getAverageStrategy());
        policy.setRecoveryStrategy(request.getRecoveryStrategy());
        policy.setRoundingScale(request.getRoundingScale());
        policy.setRoundingStrategy(request.getRoundingStrategy());
        policy.setMissingGradeAsZero(Boolean.TRUE.equals(request.getMissingGradeAsZero()));
        policy.setActive(isActive);
        policy.setActiveScopeKey(scopeKey);
        policy.setPolicyVersion(policy.getPolicyVersion() + 1);
        policy.setUpdatedAt(Instant.now());

        return GradingPolicyResponse.from(policyRepository.saveAndFlush(policy));
    }

    @Transactional
    public void deactivate(Long id) {
        GradingPolicy policy = findEntityById(id);
        policy.setActive(false);
        policy.setActiveScopeKey(null);
        policy.setUpdatedAt(Instant.now());
        policyRepository.saveAndFlush(policy);
    }

    private GradingPolicy buildFallbackPolicy() {
        GradingPolicy fallback = new GradingPolicy();
        fallback.setCode("SYSTEM-FALLBACK");
        fallback.setName("Unconfigured System Fallback Policy");
        fallback.setPassingScore(new BigDecimal("6.00"));
        fallback.setMaxScore(new BigDecimal("10.00"));
        fallback.setScaleMode(ScaleMode.POINTS);
        fallback.setAverageStrategy(AverageStrategy.WEIGHTED_AVERAGE);
        fallback.setRecoveryStrategy(RecoveryStrategy.REPLACE_IF_HIGHER);
        fallback.setRoundingScale(2);
        fallback.setRoundingStrategy(RoundingStrategy.HALF_UP);
        fallback.setMissingGradeAsZero(false);
        fallback.setActive(true);
        fallback.setPolicyVersion(0);
        return fallback;
    }

    private BigDecimal resolveMaxScore(BigDecimal requested, ScaleMode scaleMode) {
        if (scaleMode == ScaleMode.PERCENTAGE) {
            return new BigDecimal("100.00");
        }
        return requested != null ? requested : new BigDecimal("10.00");
    }

    private void validateScaleAndPassingScore(BigDecimal passingScore, BigDecimal maxScore, ScaleMode scaleMode) {
        if (scaleMode == ScaleMode.PERCENTAGE && passingScore.compareTo(new BigDecimal("100.00")) > 0) {
            throw new BusinessRuleException("passingScore cannot exceed 100.00 for PERCENTAGE scale");
        }
        if (scaleMode == ScaleMode.POINTS && passingScore.compareTo(maxScore) > 0) {
            throw new BusinessRuleException("passingScore cannot exceed policy maxScore (" + maxScore + ")");
        }
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
