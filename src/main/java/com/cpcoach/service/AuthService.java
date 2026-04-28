package com.cpcoach.service;

import com.cpcoach.client.CodeforcesClient;
import com.cpcoach.dto.AuthResponse;
import com.cpcoach.dto.LoginRequest;
import com.cpcoach.dto.RegisterRequest;
import com.cpcoach.dto.UserDto;
import com.cpcoach.exception.CodeforcesHandleTakenException;
import com.cpcoach.exception.InvalidCodeforcesHandleException;
import com.cpcoach.exception.UsernameTakenException;
import com.cpcoach.model.Role;
import com.cpcoach.model.User;
import com.cpcoach.repository.UserRepository;
import com.cpcoach.security.JwtService;
import com.cpcoach.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Account lifecycle: register, login, link CF handle, fetch own profile.
 *
 * Username normalisation: stored lowercase, looked up case-insensitively.
 * CF handle preserved with original casing (CF is case-sensitive on display
 * but treats handles as case-insensitive on lookup — we store what the user
 * typed for display purposes).
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository         userRepository;
    private final BCryptPasswordEncoder  passwordEncoder;
    private final AuthenticationManager  authenticationManager;
    private final JwtService             jwtService;
    private final CodeforcesClient       codeforcesClient;
    private final SecurityUtils          securityUtils;

    /**
     * Register a new account.
     *   1. Normalise username to lowercase, check uniqueness → 409 on collision.
     *   2. If CF handle provided: check uniqueness in DB → 409,
     *      then verify it exists on CF → 400 if not, 502 if CF is down.
     *   3. Hash password, persist, return signed token.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalisedUsername = request.getUsername().toLowerCase().trim();

        if (userRepository.existsByUsernameIgnoreCase(normalisedUsername)) {
            throw new UsernameTakenException(normalisedUsername);
        }

        String cfHandle = (request.getCodeforcesHandle() != null
                && !request.getCodeforcesHandle().isBlank())
                ? request.getCodeforcesHandle().trim()
                : null;

        if (cfHandle != null) {
            if (userRepository.existsByCodeforcesHandle(cfHandle)) {
                throw new CodeforcesHandleTakenException(cfHandle);
            }
            if (!codeforcesClient.verifyHandleExists(cfHandle)) {
                throw new InvalidCodeforcesHandleException(cfHandle);
            }
        }

        User user = User.builder()
                .username(normalisedUsername)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .codeforcesHandle(cfHandle)
                .roles(new HashSet<>(Set.of(Role.USER)))
                .build();
        user = userRepository.save(user);

        String token = jwtService.generateToken(user);
        return AuthResponse.builder()
                .token(token)
                .username(user.getUsername())
                .expiresAt(jwtService.extractExpiry(token))
                .build();
    }

    /**
     * Authenticate against the AuthenticationManager (which delegates to
     * CustomUserDetailsService + BCrypt). On success: update lastLoginAt,
     * return a fresh token. BadCredentialsException bubbles to GlobalExceptionHandler → 401.
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String username = request.getUsername().toLowerCase().trim();

        // Throws BadCredentialsException → 401 if either field is wrong.
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, request.getPassword()));

        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated user disappeared between auth check and load: " + username));

        user.setLastLoginAt(LocalDateTime.now());
        // No explicit save — managed entity inside @Transactional.

        String token = jwtService.generateToken(user);
        return AuthResponse.builder()
                .token(token)
                .username(user.getUsername())
                .expiresAt(jwtService.extractExpiry(token))
                .build();
    }

    /**
     * Set or replace the current user's CF handle.
     * Same uniqueness + existence checks as registration.
     */
    @Transactional
    public UserDto updateCodeforcesHandle(String newHandle) {
        User user = securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Not authenticated"));

        String trimmed = newHandle.trim();

        // No-op if the user is "updating" to their existing handle
        if (trimmed.equalsIgnoreCase(user.getCodeforcesHandle())) {
            return toDto(user);
        }

        userRepository.findByCodeforcesHandle(trimmed)
                .filter(other -> !other.getId().equals(user.getId()))
                .ifPresent(other -> {
                    throw new CodeforcesHandleTakenException(trimmed);
                });

        if (!codeforcesClient.verifyHandleExists(trimmed)) {
            throw new InvalidCodeforcesHandleException(trimmed);
        }

        user.setCodeforcesHandle(trimmed);
        return toDto(user);
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUserProfile() {
        User user = securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Not authenticated"));
        return toDto(user);
    }

    // -------------------------------------------------------------------------

    private static UserDto toDto(User user) {
        return UserDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .codeforcesHandle(user.getCodeforcesHandle())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
