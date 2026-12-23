package br.com.telico.identity_service.service;

import java.time.Instant;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.identity_service.dto.CreateUserRequest;
import br.com.telico.identity_service.dto.LoginRequest;
import br.com.telico.identity_service.dto.LoginResponse;
import br.com.telico.identity_service.dto.UserProfileResponse;
import br.com.telico.identity_service.exception.DuplicateResourceException;
import br.com.telico.identity_service.exception.InvalidCredentialsException;
import br.com.telico.identity_service.exception.ResourceNotFoundException;
import br.com.telico.identity_service.model.UserAccount;
import br.com.telico.identity_service.model.UserRole;
import br.com.telico.identity_service.repository.UserAccountRepository;
import br.com.telico.identity_service.security.JwtTokenService;
import br.com.telico.identity_service.security.JwtTokenService.IssuedToken;

@Service
public class AuthService {

    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.getEmail());
        UserAccount user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!user.isActive() || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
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
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        return UserProfileResponse.from(userRepository.saveAndFlush(user));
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
        user.setActive(false);
        user.setUpdatedAt(Instant.now());
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }
}
