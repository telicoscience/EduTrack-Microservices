package br.com.telico.identity_service.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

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
import br.com.telico.identity_service.exception.AccountLockedException;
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
import br.com.telico.identity_service.security.PiiRedactor;
import br.com.telico.identity_service.security.TokenHashUtil;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountRepository userRepository;
    private final AccountTokenRepository accountTokenRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AccountTokenDeliveryPort tokenDeliveryPort;
    private final long activationTokenSeconds;
    private final long resetTokenSeconds;
    private final long refreshTokenSeconds;
    private final int maxFailedLoginAttempts;
    private final long lockoutSeconds;
    private final MeterRegistry meterRegistry;

    public AuthService(
            UserAccountRepository userRepository,
            AccountTokenRepository accountTokenRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AccountTokenDeliveryPort tokenDeliveryPort,
            long activationTokenSeconds,
            long resetTokenSeconds,
            long refreshTokenSeconds,
            int maxFailedLoginAttempts,
            long lockoutSeconds
    ) {
        this(userRepository, accountTokenRepository, refreshSessionRepository, passwordEncoder,
                jwtTokenService, tokenDeliveryPort, activationTokenSeconds, resetTokenSeconds,
                refreshTokenSeconds, maxFailedLoginAttempts, lockoutSeconds, null);
    }

    @Autowired
    public AuthService(
            UserAccountRepository userRepository,
            AccountTokenRepository accountTokenRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AccountTokenDeliveryPort tokenDeliveryPort,
            @Value("${app.security.activation-token-seconds:86400}") long activationTokenSeconds,
            @Value("${app.security.reset-token-seconds:1800}") long resetTokenSeconds,
            @Value("${app.jwt.refresh-expiration-seconds:604800}") long refreshTokenSeconds,
            @Value("${app.security.max-failed-attempts:5}") int maxFailedLoginAttempts,
            @Value("${app.security.lockout-seconds:300}") long lockoutSeconds,
            MeterRegistry meterRegistry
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
        this.maxFailedLoginAttempts = maxFailedLoginAttempts;
        this.lockoutSeconds = lockoutSeconds;
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            Counter.builder("edutrack_auth_logins_total")
                    .description("Authentication login outcomes without personal identifiers")
                    .tag("outcome", "success")
                    .register(meterRegistry);
            Counter.builder("edutrack_auth_logins_total")
                    .description("Authentication login outcomes without personal identifiers")
                    .tag("outcome", "invalid_credentials")
                    .register(meterRegistry);
            Counter.builder("edutrack_auth_logins_total")
                    .description("Authentication login outcomes without personal identifiers")
                    .tag("outcome", "locked")
                    .register(meterRegistry);
        }
    }

    private void recordLoginMetric(String outcome) {
        if (meterRegistry != null) {
            Counter.builder("edutrack_auth_logins_total")
                    .description("Authentication login outcomes without personal identifiers")
                    .tag("outcome", outcome)
                    .register(meterRegistry)
                    .increment();
        }
    }

    @Transactional(noRollbackFor = {InvalidCredentialsException.class, AccountLockedException.class})
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        UserAccount user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> {
                    recordLoginMetric("invalid_credentials");
                    return new InvalidCredentialsException("Invalid email or password");
                });

        Instant now = Instant.now();
        if (user.getLockedUntil() != null) {
            if (now.isBefore(user.getLockedUntil())) {
                long remaining = Math.max(1L, Duration.between(now, user.getLockedUntil()).getSeconds());
                recordLoginMetric("locked");
                throw new AccountLockedException(
                        "Account temporarily locked due to repeated failed login attempts. Try again later.",
                        remaining
                );
            }
            // Lockout window elapsed; clear lock before evaluating credentials
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }

        if (!user.isActive() || !user.isActivated()) {
            recordLoginMetric("invalid_credentials");
            throw new InvalidCredentialsException("Invalid email or password");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            user.setUpdatedAt(now);
            if (attempts >= maxFailedLoginAttempts) {
                user.setLockedUntil(now.plusSeconds(lockoutSeconds));
                userRepository.saveAndFlush(user);
                audit("LOGIN_LOCKED", user.getId(), user.getEmail(), "attempts=" + attempts + " lockoutSeconds=" + lockoutSeconds);
                recordLoginMetric("locked");
                throw new AccountLockedException(
                        "Account temporarily locked due to repeated failed login attempts. Try again later.",
                        lockoutSeconds
                );
            }
            userRepository.saveAndFlush(user);
            recordLoginMetric("invalid_credentials");
            throw new InvalidCredentialsException("Invalid email or password");
        }

        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user.setUpdatedAt(now);
            userRepository.saveAndFlush(user);
        }

        recordLoginMetric("success");
        return issueSessionResponse(user, UUID.randomUUID().toString());
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public LoginResponse refresh(RefreshTokenRequest request) {
        String hash = TokenHashUtil.sha256Hex(request.getRefreshToken().trim());
        RefreshSession existing = refreshSessionRepository.findByTokenHash(hash)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired refresh session"));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null || existing.getReplacedByHash() != null) {
            revokeFamily(existing.getFamilyId(), now);
            audit("SESSION_REUSE_DETECTED", existing.getUserId(), null, "familyId=" + existing.getFamilyId());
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
            refreshSessionRepository.findByTokenHash(hash).ifPresent(session -> {
                revokeFamily(session.getFamilyId(), now);
                audit("SESSION_REVOKED", session.getUserId(), null, "scope=family");
            });
        } else if (authenticatedUserId != null) {
            revokeAllUserSessions(authenticatedUserId, now);
            audit("SESSION_REVOKED", authenticatedUserId, null, "scope=user");
        }
    }

    @Transactional
    public void logoutAll(Long userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        Instant now = Instant.now();
        user.setTokensValidAfter(now.plusSeconds(1));
        user.setUpdatedAt(now);
        userRepository.saveAndFlush(user);
        revokeAllUserSessions(userId, now);
        audit("SESSION_REVOKED", userId, user.getEmail(), "scope=all");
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

        UserAccount saved = userRepository.saveAndFlush(user);
        audit("USER_CREATED", saved.getId(), saved.getEmail(), "role=" + saved.getRole());
        return UserProfileResponse.from(saved);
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
        audit("USER_INVITED", saved.getId(), saved.getEmail(), "role=" + saved.getRole());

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
        UserAccount saved = userRepository.saveAndFlush(user);
        audit("ACCOUNT_ACTIVATED", saved.getId(), saved.getEmail(), "role=" + saved.getRole());
        return UserProfileResponse.from(saved);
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
        audit("PASSWORD_CHANGED", user.getId(), user.getEmail(), "sessionsRevoked=true");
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
        audit("PASSWORD_RESET_COMPLETED", user.getId(), user.getEmail(), "sessionsRevoked=true");
    }

    @Transactional
    public UserProfileResponse updateLinkedEntity(Long userId, Long linkedEntityId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("UserAccount", userId));
        user.setLinkedEntityId(linkedEntityId);
        user.setUpdatedAt(Instant.now());
        UserAccount saved = userRepository.saveAndFlush(user);
        audit("USER_LINK_UPDATED", saved.getId(), saved.getEmail(), "linkedEntityId=" + linkedEntityId);
        return UserProfileResponse.from(saved);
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
        UserAccount saved = userRepository.saveAndFlush(user);
        audit("USER_DEACTIVATED", saved.getId(), saved.getEmail(), "sessionsRevoked=true");
        return UserProfileResponse.from(saved);
    }

    private void audit(String event, Long userId, String email, String details) {
        log.info("[SECURITY_AUDIT] event={} userId={} email={} {}",
                event, userId, email != null ? PiiRedactor.maskEmail(email) : "n/a", details);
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
