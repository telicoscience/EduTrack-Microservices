package br.com.telico.student_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.student_service.model.Guardian;

public interface GuardianRepository extends JpaRepository<Guardian, Long> {
    Optional<Guardian> findByEmailIgnoreCase(String email);
    Optional<Guardian> findByIdentityUserId(String identityUserId);
    boolean existsByEmailIgnoreCase(String email);
    List<Guardian> findByActiveTrue();
}
