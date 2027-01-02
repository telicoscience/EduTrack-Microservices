package br.com.telico.grade_service.security;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "Authentication required", request.getRequestURI()))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeError(response, HttpStatus.FORBIDDEN, "You do not have permission to access this resource", request.getRequestURI()))
                )
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness", "/actuator/prometheus").permitAll()
                        .requestMatchers(HttpMethod.GET, "/grading-policies/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/grading-policies/**").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/grading-policies/**").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.GET, "/grades/*/history", "/grades/student/*/history").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.POST, "/grades/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.PUT, "/grades/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.GET, "/analytics/overview", "/analytics/data-quality", "/analytics/bncc-diagnostics/classroom/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.POST, "/analytics/bncc-diagnostics/**", "/analytics/reinforcement-tracks/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.PATCH, "/analytics/reinforcement-tracks/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.GET, "/analytics/students/**", "/analytics/bncc-diagnostics/student/**", "/analytics/reinforcement-tracks/student/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/report-cards/documents/verify/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/report-cards/documents/issue").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.GET, "/report-cards/classroom/**").hasAnyRole("MANAGER", "TEACHER")
                        .requestMatchers(HttpMethod.GET, "/grades/**", "/report-cards/**").authenticated()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:8088,http://127.0.0.1:8088}") String allowedOrigins
    ) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Idempotency-Key"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message, String path) {
        try {
            response.setStatus(status.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", Instant.now().toString());
            body.put("status", status.value());
            body.put("error", status.getReasonPhrase());
            body.put("message", message);
            body.put("path", path);
            objectMapper.writeValue(response.getOutputStream(), body);
        } catch (Exception ignored) {
        }
    }
}
