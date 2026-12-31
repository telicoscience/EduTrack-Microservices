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
import br.com.telico.identity_service.dto.ResetPasswordRequest;
import br.com.telico.identity_service.dto.UserProfileResponse;
import br.com.telico.identity_service.exception.BusinessRuleException;
import br.com.telico.identity_service.exception.DuplicateResourceException;
import br.com.telico.identity_service.exception.InvalidCredentialsException;
import br.com.telico.identity_service.exception.ResourceNotFoundException;
import br.com.telico.identity_service.exception.TokenExpiredException;
import br.com.telico.identity_service.model.AccountToken;
import br.com.telico.identity_service.model.AccountTokenType;
import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.AccountTokenRepository;
import br.com.telico.identity_service.repository.UserAccountRepository;
import br.com.telico.identity_service.security.JwtTokenService;
import br.com.telico.identity_service.security.JwtTokenService.IssuedToken;
import br.com.telico.identity_service.security.PasswordPolicyValidator;
import br.com.telico.identity_service.security.TokenHashUtil;

@Service
public class AuthService {

    private final UserAccountRepository userRepository;
    private final AccountTokenRepository accountTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AccountTokenDeliveryPort tokenDeliveryPort;
    private final long activationTokenSeconds;
    private final long resetTokenSeconds;

    public AuthService(
            UserAccountRepository userRepository,
            AccountTokenRepository accountTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AccountTokenDeliveryPort tokenDeliveryPort,
            @Value("${app.security.activation-token-seconds:86400}") long activationTokenSeconds,
            @Value("${app.security.reset-token-seconds:1800}") long resetTokenSeconds
    ) {
        this.userRepository = userRepository;
        this.accountTokenRepository = accountTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.tokenDeliveryPort = tokenDeliveryPort;
        this.activationTokenSeconds = activationTokenSeconds;
        this.resetTokenSeconds = resetTokenSeconds;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        UserAccount user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!user.isActive() || !user.isActivated()
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        IssuedToken issued = jwtTokenService.issueToken(user);
        return new LoginResponse(
                issued.token(),
                "Bearer",
                issued.expiresIn(),
                issued.expiresAt(),
                UserProfileResponse.from(user)
        );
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
        // Unusable random placeholder password until activation sets a user-chosen strong password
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
        user.setTokensValidAfter(now);
        user.setUpdatedAt(now);
        userRepository.saveAndFlush(user);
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
        user.setTokensValidAfter(now);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(now);
        token.setUsedAt(now);

        accountTokenRepository.saveAndFlush(token);
        userRepository.saveAndFlush(user);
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
        user.setTokensValidAfter(now);
        user.setUpdatedAt(now);
        invalidateUnusedTokens(userId, AccountTokenType.ACTIVATION);
        invalidateUnusedTokens(userId, AccountTokenType.PASSWORD_RESET);
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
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
