package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * One row in /users/me/hints. The {@code accessedAt} timestamp is when
 * THIS user received the hint (from cache or freshly generated), which
 * may differ from when the hint was first created in the system.
 */
@Data
@Builder
public class HintHistoryDto {
    private Long          hintId;
    private int           contestId;
    private String        problemIndex;
    private String        problemName;
    private Integer       rating;          // nullable on Problem
    private String        level;           // HintLevel enum name
    private LocalDateTime accessedAt;
}
