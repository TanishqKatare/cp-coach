package com.cpcoach.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "username must not be blank")
    @Size(min = 3, max = 30, message = "username must be 3–30 characters")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$",
             message = "username may only contain letters, digits, underscore, and hyphen")
    @Schema(description = "Account username (case-insensitive, stored lowercase)",
            example = "kataria")
    private String username;

    @NotBlank(message = "password must not be blank")
    @Size(min = 8, max = 128, message = "password must be 8–128 characters")
    @Schema(description = "Plaintext password (sent over HTTPS in production, hashed with BCrypt)",
            example = "supersecret123",
            minLength = 8)
    private String password;

    /**
     * Optional Codeforces handle. When provided, validated against the CF API
     * before account creation. CF handles are 3–24 chars, alphanumeric + underscore.
     */
    @Size(min = 3, max = 24, message = "codeforcesHandle must be 3–24 characters")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$",
             message = "codeforcesHandle may only contain letters, digits, and underscore")
    @Schema(description = "Codeforces handle (optional). Verified against the CF API at registration.",
            example = "tourist",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String codeforcesHandle;
}
