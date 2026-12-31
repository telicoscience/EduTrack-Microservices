package br.com.telico.identity_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.identity_service.model.RefreshSession;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, Long> {

    Optional<RefreshSession> findByTokenHash(String tokenHash);

    List<RefreshSession> findByFamilyIdAndRevokedAtIsNull(String familyId);

    List<RefreshSession> findByUserIdAndRevokedAtIsNull(Long userId);
}
