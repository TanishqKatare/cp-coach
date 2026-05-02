package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * One row in /users/me/submissions. {@code accessedAt} is when THIS user
 * triggered the analysis — distinct from the underlying Submission's
 * analyzedAt for cache-hit cases.
 */
@Data
@Builder
public class SubmissionHistoryDto {
    private Long          submissionId;
    private int           contestId;
    private String        problemIndex;
    private String        problemName;
    private String        language;        // Language enum name
    private String        verdict;         // Verdict enum name
    private String        bugCategory;     // BugCategory enum name
    private String        subtletyLevel;   // SubtletyLevel enum name; null for pre-Weekend-4 rows
    private LocalDateTime accessedAt;
}
