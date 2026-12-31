package br.com.telico.identity_service.security;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import br.com.telico.identity_service.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final UserAccountRepository userAccountRepository;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            UserAccountRepository userAccountRepository
    ) {
        this.jwtTokenService = jwtTokenService;
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            jwtTokenService.verify(token).ifPresent(user -> {
                if (isAccountSessionValid(user)) {
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            });
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAccountSessionValid(AuthenticatedUser principal) {
        try {
            Long userId = Long.parseLong(principal.userId());
            return userAccountRepository.findById(userId)
                    .map(account -> {
                        if (!account.isActive() || !account.isActivated()) {
                            return false;
                        }
                        Instant revokedBefore = account.getTokensValidAfter();
                        if (revokedBefore != null && principal.issuedAt() != null) {
                            // JWT iat has 1-second resolution; reject tokens issued before revocation second
                            return !principal.issuedAt().isBefore(Instant.ofEpochSecond(revokedBefore.getEpochSecond()));
                        }
                        return true;
                    })
                    .orElse(false);
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
