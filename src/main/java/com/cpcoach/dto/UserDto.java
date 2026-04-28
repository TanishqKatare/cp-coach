package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Public user view. Never includes the password hash or roles —
 * those are server-only concerns.
 */
@Data
@Builder
public class UserDto {
    private Long          id;
    private String        username;
    private String        codeforcesHandle;   // nullable
    private LocalDateTime createdAt;
}
