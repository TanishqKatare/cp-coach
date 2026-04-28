package com.cpcoach.security;

import com.cpcoach.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * JWT generation and validation using JJWT 0.12.x.
 *
 * Algorithm: HS256. Key derived from the UTF-8 bytes of jwt.secret.
 * The @PostConstruct in JwtProperties already guarantees the secret is ≥ 32 bytes.
 */
@Service
@Slf4j
public class JwtService {

    private final SecretKey    key;
    private final JwtProperties props;

    public JwtService(JwtProperties props) {
        this.props = props;
        this.key   = Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Generate a signed JWT for the given user.
     * Subject is the stored (lowercase) username.
     * Roles are embedded as a custom claim for potential future use;
     * authority resolution at request time always re-loads from the DB.
     */
    public String generateToken(User user) {
        Instant now    = Instant.now();
        Instant expiry = now.plusMillis(props.getExpiration());

        return Jwts.builder()
                .subject(user.getUsername())
                .issuer(props.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key)
                .compact();
    }

    /** Return the instant at which the token expires — used to populate AuthResponse.expiresAt. */
    public Instant extractExpiry(String token) {
        return extractClaims(token).getExpiration().toInstant();
    }

    /** Extract the username (subject) from a raw token string. May throw JwtException. */
    public String extractUsername(String token) {
        return extractClaims(token).getSubject();
    }

    /**
     * Parse and verify the token's signature and expiry.
     * Returns false (rather than throwing) for any validation failure so the
     * filter can treat an invalid token the same as an absent one.
     */
    public boolean validateToken(String token, UserDetails userDetails) {
        try {
            Claims claims   = extractClaims(token);
            String username = claims.getSubject();
            boolean expired = claims.getExpiration().before(new Date());
            return username.equals(userDetails.getUsername()) && !expired;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT validation failed: {}", e.getMessage());
            return false;
        }
    }

    /** Parse and return all claims. Throws JwtException on invalid/expired token. */
    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
