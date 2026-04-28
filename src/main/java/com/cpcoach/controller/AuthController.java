package com.cpcoach.controller;

import com.cpcoach.dto.AuthResponse;
import com.cpcoach.dto.CfHandleRequest;
import com.cpcoach.dto.LoginRequest;
import com.cpcoach.dto.RegisterRequest;
import com.cpcoach.dto.UserDto;
import com.cpcoach.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Account lifecycle — register, login, link CF handle, profile")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(
        summary = "Register a new account",
        description = """
            Creates a new user. Username is stored lowercase and is unique. \
            Password must be at least 8 characters and is hashed with BCrypt \
            (strength 12) before persistence.

            The codeforcesHandle field is optional. When provided, it is \
            verified against the public Codeforces user.info API before the \
            account is created — fake handles are rejected with 400. The \
            handle can also be added or changed later via /api/v1/auth/cf-handle.

            Returns the JWT to use immediately as `Authorization: Bearer <token>`.""",
        responses = {
            @ApiResponse(responseCode = "201", description = "Account created",
                content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400",
                description = "Validation failure or invalid Codeforces handle"),
            @ApiResponse(responseCode = "409",
                description = "Username or codeforcesHandle already taken"),
            @ApiResponse(responseCode = "502", description = "Codeforces API is unavailable")
        }
    )
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(
        summary = "Login with username and password",
        description = "Returns a fresh JWT. Updates lastLoginAt on success. " +
                      "Wrong username or password → 401.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Authenticated",
                content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation failure (missing field)"),
            @ApiResponse(responseCode = "401", description = "Wrong username or password")
        }
    )
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/cf-handle")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Link or update the authenticated user's Codeforces handle",
        description = "Verifies the new handle exists on Codeforces and is not already " +
                      "linked to another account. Use this for users who registered " +
                      "without a handle, or who want to change theirs.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Handle linked",
                content = @Content(schema = @Schema(implementation = UserDto.class))),
            @ApiResponse(responseCode = "400", description = "Handle does not exist on Codeforces"),
            @ApiResponse(responseCode = "401", description = "Not authenticated"),
            @ApiResponse(responseCode = "409", description = "Handle already linked to another account"),
            @ApiResponse(responseCode = "502", description = "Codeforces API is unavailable")
        }
    )
    public ResponseEntity<UserDto> updateCfHandle(@Valid @RequestBody CfHandleRequest request) {
        return ResponseEntity.ok(authService.updateCodeforcesHandle(request.getCodeforcesHandle()));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Profile of the authenticated user",
        responses = {
            @ApiResponse(responseCode = "200", description = "Profile",
                content = @Content(schema = @Schema(implementation = UserDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated")
        }
    )
    public ResponseEntity<UserDto> me() {
        return ResponseEntity.ok(authService.getCurrentUserProfile());
    }
}
