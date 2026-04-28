package com.cpcoach.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "username must not be blank")
    @Schema(description = "Account username (case-insensitive)", example = "kataria")
    private String username;

    @NotBlank(message = "password must not be blank")
    @Schema(description = "Plaintext password", example = "supersecret123")
    private String password;
}
