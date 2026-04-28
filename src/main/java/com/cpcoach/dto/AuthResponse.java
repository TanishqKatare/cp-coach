package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Returned by /register and /login. Clients store the token and send it
 * as {@code Authorization: Bearer <token>} on subsequent requests.
 */
@Data
@Builder
public class AuthResponse {
    private String  token;
    private String  username;
    private Instant expiresAt;
}
