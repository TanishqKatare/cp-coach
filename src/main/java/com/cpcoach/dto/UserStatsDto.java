package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Lightweight account dashboard. All counts are computed via repository
 * COUNT queries — entities are never loaded.
 *
 * distinctProblemsAttempted is the union of problem IDs across both
 * hints and submissions: a problem the user requested a hint for AND
 * submitted a failed solution to is counted once.
 */
@Data
@Builder
public class UserStatsDto {
    private long          totalHintsRequested;
    private long          totalSubmissionsAnalyzed;
    private long          distinctProblemsAttempted;
    private LocalDateTime joinedAt;
}
