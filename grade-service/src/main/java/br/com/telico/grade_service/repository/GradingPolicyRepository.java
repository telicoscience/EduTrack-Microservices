package br.com.telico.grade_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.GradingPolicy;

public interface GradingPolicyRepository extends JpaRepository<GradingPolicy, Long> {
    Optional<GradingPolicy> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
    Optional<GradingPolicy> findByActiveScopeKey(String activeScopeKey);
    List<GradingPolicy> findByActiveTrue();
}
