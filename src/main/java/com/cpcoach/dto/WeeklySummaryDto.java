package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Response for GET /api/v1/users/me/weekly-summary.
 *
 * greeting, observations, suggestion: prose from Claude.
 * dataConfidence: HIGH|MEDIUM|LOW — precomputed from submission count in window.
 * isoYearWeek: the ISO 8601 week key this summary covers, e.g. "2026-W18".
 * generatedAt: when the summary was created (or last regenerated).
 * cached: true when returning a stored summary without calling Claude.
 */
@Data
@Builder
public class WeeklySummaryDto {
    private String        greeting;
    private String        observations;
    private String        suggestion;
    private String        dataConfidence;
    private String        isoYearWeek;
    private LocalDateTime generatedAt;
    private boolean       cached;
}
