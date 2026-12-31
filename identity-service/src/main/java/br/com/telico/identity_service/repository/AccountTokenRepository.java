package br.com.telico.identity_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.identity_service.model.AccountToken;
import br.com.telico.identity_service.model.AccountTokenType;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    Optional<AccountToken> findByTokenHashAndType(String tokenHash, AccountTokenType type);

    List<AccountToken> findByUserIdAndTypeAndUsedAtIsNull(Long userId, AccountTokenType type);
}
