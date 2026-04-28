package com.cpcoach.security;

import com.cpcoach.model.User;
import com.cpcoach.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Single point of access to "who is calling this request" so we don't
 * sprinkle SecurityContextHolder calls across services.
 *
 * Returns Optional rather than throwing for the common case where a public
 * endpoint may be called with or without a token — services decide whether
 * an absent user is an error.
 */
@Component
@RequiredArgsConstructor
public class SecurityUtils {

    private final UserRepository userRepository;

    /**
     * Username of the authenticated principal, or empty if the request is
     * anonymous (no token, or the token was rejected by the filter).
     */
    public Optional<String> getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return Optional.empty();
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof UserDetails ud) {
            return Optional.of(ud.getUsername());
        }
        if (principal instanceof String s) {
            return Optional.of(s);
        }
        return Optional.empty();
    }

    /**
     * Load the current user's full entity from the DB.
     * Empty when the request is anonymous OR when the principal's username
     * no longer corresponds to a row (account deleted while the token is
     * still valid — extremely rare but handled defensively).
     */
    public Optional<User> getCurrentUser() {
        return getCurrentUsername().flatMap(userRepository::findByUsernameIgnoreCase);
    }
}
