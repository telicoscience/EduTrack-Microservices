package br.com.telico.identity_service.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.identity_service.dto.ActivateAccountRequest;
import br.com.telico.identity_service.dto.ChangePasswordRequest;
import br.com.telico.identity_service.dto.CreateUserRequest;
import br.com.telico.identity_service.dto.ForgotPasswordRequest;
import br.com.telico.identity_service.dto.InviteUserRequest;
import br.com.telico.identity_service.dto.InviteUserResponse;
import br.com.telico.identity_service.dto.LoginRequest;
import br.com.telico.identity_service.dto.LoginResponse;
import br.com.telico.identity_service.dto.RefreshTokenRequest;
import br.com.telico.identity_service.dto.ResetPasswordRequest;
import br.com.telico.identity_service.dto.UserProfileResponse;
import br.com.telico.identity_service.exception.BusinessRuleException;
import br.com.telico.identity_service.exception.DuplicateResourceException;
import br.com.telico.identity_service.exception.InvalidCredentialsException;
import br.com.telico.identity_service.exception.ResourceNotFoundException;
import br.com.telico.identity_service.exception.TokenExpiredException;
import br.com.telico.identity_service.model.AccountToken;
import br.com.telico.identity_service.model.AccountTokenType;
import br.com.telico.identity_service.model.RefreshSession;
import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.AccountTokenRepository;
import br.com.telico.identity_service.repository.RefreshSessionRepository;
import br.com.telico.identity_service.repository.UserAccountRepository;
import br.com.telico.identity_service.security.JwtTokenService;
import br.com.telico.identity_service.security.JwtTokenService.IssuedToken;
import br.com.telico.identity_service.security.PasswordPolicyValidator;
import br.com.telico.identity_service.security.TokenHashUtil;

@Service
public class AuthService {

    private final UserAccountRepository userRepository;
    private final AccountTokenRepository accountTokenRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AccountTokenDeliveryPort tokenDeliveryPort;
    private final long activationTokenSeconds;
    private final long resetTokenSeconds;
    private final long refreshTokenSeconds;

    public AuthService(
            UserAccountRepository userRepository,
            AccountTokenRepository accountTokenRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AccountTokenDeliveryPort tokenDeliveryPort,
            @Value("${app.security.activation-token-seconds:86400}") long activationTokenSeconds,
            @Value("${app.security.reset-token-seconds:1800}") long resetTokenSeconds,
            @Value("${app.jwt.refresh-expiration-seconds:604800}") long refreshTokenSeconds
    ) {
        this.userRepository = userRepository;
        this.accountTokenRepository = accountTokenRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.tokenDeliveryPort = tokenDeliveryPort;
        this.activationTokenSeconds = activationTokenSeconds;
        this.resetTokenSeconds = resetTokenSeconds;
        this.refreshTokenSeconds = refreshTokenSeconds;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        UserAccount user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!user.isActive() || !user.isActivated()
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        return issueSessionResponse(user, UUID.randomUUID().toString());
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public LoginResponse refresh(RefreshTokenRequest request) {
        String hash = TokenHashUtil.sha256Hex(request.getRefreshToken().trim());
        RefreshSession existing = refreshSessionRepository.findByTokenHash(hash)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired refresh session"));

        Instant now = Instant.now();
        // Reuse detection: if an already-revoked or already-rotated refresh token is presented,
        // assume compromise and immediately revoke the entire session family.
        if (existing.getRevokedAt() != null || existing.getReplacedByHash() != null) {
            revokeFamily(existing.getFamilyId(), now);
            throw new InvalidCredentialsException("Refresh token reuse detected; session family revoked");
        }

        if (now.isAfter(existing.getExpiresAt())) {
            existing.setRevokedAt(now);
            refreshSessionRepository.saveAndFlush(existing);
            throw new InvalidCredentialsException("Refresh session has expired");
        }

        UserAccount user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new InvalidCredentialsException("Account is unavailable"));
        if (!user.isActive() || !user.isActivated()) {
            revokeFamily(existing.getFamilyId(), now);
            throw new InvalidCredentialsException("Account has been deactivated");
        }

        // Rotate refresh token within the same family
        String newRawRefresh = TokenHashUtil.generateOpaqueToken();
        String newHash = TokenHashUtil.sha256Hex(newRawRefresh);
        Instant newRefreshExpiry = now.plusSeconds(refreshTokenSeconds);

        existing.setRevokedAt(now);
        existing.setLastUsedAt(now);
        existing.setReplacedByHash(newHash);
        refreshSessionRepository.saveAndFlush(existing);

        RefreshSession rotated = new RefreshSession();
        rotated.setFamilyId(existing.getFamilyId());
        rotated.setUserId(user.getId());
        rotated.setTokenHash(newHash);
        rotated.setCreatedAt(now);
        rotated.setExpiresAt(newRefreshExpiry);
        refreshSessionRepository.saveAndFlush(rotated);

        IssuedToken issued = jwtTokenService.issueToken(user);
        return new LoginResponse(
                issued.token(),
                "Bearer",
                issued.expiresIn(),
                issued.expiresAt(),
                newRawRefresh,
                newRefreshExpiry,
                UserProfileResponse.from(user)
        );
    }

    @Transactional
    public void logout(String rawRefreshToken, Long authenticatedUserId) {
        Instant now = Instant.now();
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = TokenHashUtil.sha256Hex(rawRefreshToken.trim());
            refreshSessionRepository.findByTokenHash(hash)
                    .ifPresent(session -> revokeFamily(session.getFamilyId(), now));
        } else if (authenticatedUserId != null) {
            revokeAllUserSessions(authenticatedUserId, now);
        }
    }

    @Transactional
    public void logoutAll(Long userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        Instant now = Instant.now();
        // Advance revocation watermark by +1s so any JWT issued in the current second is rejected immediately
        user.setTokensValidAfter(now.plusSeconds(1));
        user.setUpdatedAt(now);
        userRepository.saveAndFlush(user);
        revokeAllUserSessions(userId, now);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse findById(Long id) {
        UserAccount user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", id));
        return UserProfileResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<UserProfileResponse> listUsers(UserRole role) {
        List<UserAccount> users = role != null
                ? userRepository.findByRoleOrderByIdAsc(role)
                : userRepository.findAll();
        return users.stream().map(UserProfileResponse::from).toList();
    }

    @Transactional
    public UserProfileResponse createUser(CreateUserRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("User account already exists with email: " + normalizedEmail);
        }

        Instant now = Instant.now();
        UserAccount user = new UserAccount();
        user.setEmail(normalizedEmail);
        user.setFullName(request.getFullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setLinkedEntityId(request.getLinkedEntityId());
        user.setActive(true);
        user.setActivated(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }

    @Transactional
    public InviteUserResponse inviteUser(InviteUserRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("User account already exists with email: " + normalizedEmail);
        }

        Instant now = Instant.now();
        UserAccount user = new UserAccount();
        user.setEmail(normalizedEmail);
        user.setFullName(request.getFullName().trim());
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString() + "!Aa1"));
        user.setRole(request.getRole());
        user.setLinkedEntityId(request.getLinkedEntityId());
        user.setSchoolCode(request.getSchoolCode());
        user.setActive(true);
        user.setActivated(false);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        UserAccount saved = userRepository.saveAndFlush(user);
        Instant expiresAt = issueAccountToken(saved, AccountTokenType.ACTIVATION, activationTokenSeconds);

        return new InviteUserResponse(UserProfileResponse.from(saved), expiresAt, "QUEUED");
    }

    @Transactional
    public UserProfileResponse activateAccount(ActivateAccountRequest request) {
        PasswordPolicyValidator.validate(request.getPassword());
        AccountToken token = consumeValidToken(request.getToken(), AccountTokenType.ACTIVATION);

        UserAccount user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new InvalidCredentialsException("Account is unavailable"));
        if (!user.isActive()) {
            throw new InvalidCredentialsException("Account has been deactivated");
        }
        if (user.isActivated()) {
            throw new BusinessRuleException("Account is already activated");
        }

        Instant now = Instant.now();
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setActivated(true);
        user.setPasswordChangedAt(now);
        user.setUpdatedAt(now);
        token.setUsedAt(now);

        accountTokenRepository.saveAndFlush(token);
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        if (!user.isActive() || !user.isActivated()) {
            throw new InvalidCredentialsException("Account is not active");
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Current password is incorrect");
        }
        PasswordPolicyValidator.validate(request.getNewPassword());
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("New password must differ from current password");
        }

        Instant now = Instant.now();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordChangedAt(now);
        user.setTokensValidAfter(now.plusSeconds(1));
        user.setUpdatedAt(now);
        userRepository.saveAndFlush(user);
        revokeAllUserSessions(userId, now);
    }

    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(u -> u.isActive() && u.isActivated())
                .ifPresent(user -> {
                    invalidateUnusedTokens(user.getId(), AccountTokenType.PASSWORD_RESET);
                    issueAccountToken(user, AccountTokenType.PASSWORD_RESET, resetTokenSeconds);
                });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordPolicyValidator.validate(request.getNewPassword());
        AccountToken token = consumeValidToken(request.getToken(), AccountTokenType.PASSWORD_RESET);

        UserAccount user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new InvalidCredentialsException("Account is unavailable"));
        if (!user.isActive()) {
            throw new InvalidCredentialsException("Account has been deactivated");
        }

        Instant now = Instant.now();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordChangedAt(now);
        user.setTokensValidAfter(now.plusSeconds(1));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(now);
        token.setUsedAt(now);

        accountTokenRepository.saveAndFlush(token);
        userRepository.saveAndFlush(user);
        revokeAllUserSessions(user.getId(), now);
    }

    @Transactional
    public UserProfileResponse updateLinkedEntity(Long userId, Long linkedEntityId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        user.setLinkedEntityId(linkedEntityId);
        user.setUpdatedAt(Instant.now());
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }

    @Transactional
    public UserProfileResponse deactivate(Long userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        Instant now = Instant.now();
        user.setActive(false);
        user.setTokensValidAfter(now.plusSeconds(1));
        user.setUpdatedAt(now);
        invalidateUnusedTokens(userId, AccountTokenType.ACTIVATION);
        invalidateUnusedTokens(userId, AccountTokenType.PASSWORD_RESET);
        revokeAllUserSessions(userId, now);
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }

    private LoginResponse issueSessionResponse(UserAccount user, String familyId) {
        Instant now = Instant.now();
        String rawRefresh = TokenHashUtil.generateOpaqueToken();
        Instant refreshExpiry = now.plusSeconds(refreshTokenSeconds);

        RefreshSession session = new RefreshSession();
        session.setFamilyId(familyId);
        session.setUserId(user.getId());
        session.setTokenHash(TokenHashUtil.sha256Hex(rawRefresh));
        session.setCreatedAt(now);
        session.setExpiresAt(refreshExpiry);
        refreshSessionRepository.saveAndFlush(session);

        IssuedToken issued = jwtTokenService.issueToken(user);
        return new LoginResponse(
                issued.token(),
                "Bearer",
                issued.expiresIn(),
                issued.expiresAt(),
                rawRefresh,
                refreshExpiry,
                UserProfileResponse.from(user)
        );
    }

    private void revokeFamily(String familyId, Instant now) {
        List<RefreshSession> active = refreshSessionRepository.findByFamilyIdAndRevokedAtIsNull(familyId);
        for (RefreshSession session : active) {
            session.setRevokedAt(now);
        }
        if (!active.isEmpty()) {
            refreshSessionRepository.saveAllAndFlush(active);
        }
    }

    private void revokeAllUserSessions(Long userId, Instant now) {
        List<RefreshSession> active = refreshSessionRepository.findByUserIdAndRevokedAtIsNull(userId);
        for (RefreshSession session : active) {
            session.setRevokedAt(now);
        }
        if (!active.isEmpty()) {
            refreshSessionRepository.saveAllAndFlush(active);
        }
    }

    private Instant issueAccountToken(UserAccount user, AccountTokenType type, long ttlSeconds) {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        AccountToken entity = new AccountToken();
        entity.setUserId(user.getId());
        entity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        entity.setType(type);
        entity.setCreatedAt(now);
        entity.setExpiresAt(expiresAt);
        accountTokenRepository.saveAndFlush(entity);

        tokenDeliveryPort.deliver(user.getId(), user.getEmail(), type, rawToken, expiresAt);
        return expiresAt;
    }

    private AccountToken consumeValidToken(String rawToken, AccountTokenType expectedType) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessRuleException("Token is invalid or has already been used");
        }
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());
        AccountToken token = accountTokenRepository.findByTokenHashAndType(hash, expectedType)
                .orElseThrow(() -> new BusinessRuleException("Token is invalid or has already been used"));

        if (token.getUsedAt() != null) {
            throw new BusinessRuleException("Token has already been used");
        }
        if (Instant.now().isAfter(token.getExpiresAt())) {
            throw new TokenExpiredException("Token has expired");
        }
        return token;
    }

    private void invalidateUnusedTokens(Long userId, AccountTokenType type) {
        Instant now = Instant.now();
        List<AccountToken> openTokens = accountTokenRepository.findByUserIdAndTypeAndUsedAtIsNull(userId, type);
        for (AccountToken t : openTokens) {
            t.setUsedAt(now);
        }
        if (!openTokens.isEmpty()) {
            accountTokenRepository.saveAllAndFlush(openTokens);
        }
    }
}
