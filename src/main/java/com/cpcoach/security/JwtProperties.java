package com.cpcoach.security;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * JWT configuration bound from the {@code jwt.*} namespace in application.yml.
 *
 * All three properties are required:
 *   jwt.secret     — loaded from JWT_SECRET env var; minimum 32 bytes for HS256
 *   jwt.expiration — token lifetime in milliseconds (default 86400000 = 24 h)
 *   jwt.issuer     — embedded in every token's "iss" claim
 *
 * The @PostConstruct check fires at startup so a too-short secret is caught
 * before any HTTP request can reach the application, not on the first auth
 * attempt (which is what JJWT's WeakKeyException would give us otherwise).
 */
@Component
@ConfigurationProperties(prefix = "jwt")
@Getter
@Setter
public class JwtProperties {

    private String secret;
    private long   expiration = 86_400_000L;
    private String issuer;

    @PostConstruct
    public void validate() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT secret is not configured. Set the JWT_SECRET environment variable.");
        }
        int byteLength = secret.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength < 32) {
            throw new IllegalStateException(
                    ("JWT secret is too short: %d byte(s). HS256 requires a minimum of " +
                     "32 bytes (256 bits). Set a longer JWT_SECRET.")
                    .formatted(byteLength));
        }
    }
}
