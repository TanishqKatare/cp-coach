package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

/**
 * The single most notable submission the user made in the weekly window,
 * defined as the one with the highest SubtletyLevel (TRICKY > MODERATE > OBVIOUS),
 * with most-recent access as a tiebreaker.
 *
 * rootCause is extracted from the stored analysis JSON so Claude can reference
 * what the actual bug was — grounding the coaching observation in the real failure,
 * not a generic statement about the bug category.
 *
 * Null when the user has no submissions in the window.
 */
@Data
@Builder
public class NotableSubmission {
    private Long   submissionId;
    private int    contestId;
    private String problemIndex;
    private String problemName;
    private String verdict;        // Verdict enum name
    private String bugCategory;    // BugCategory enum name
    private String subtletyLevel;  // SubtletyLevel enum name
    private String rootCause;      // extracted from analysis JSON; may be null on parse failure
}
