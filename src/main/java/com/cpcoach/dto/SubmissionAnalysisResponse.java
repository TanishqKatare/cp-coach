package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Structured response returned by POST /api/v1/submissions/analyze.
 *
 * The six analysis fields (summary → confidence) map 1-to-1 to the JSON
 * schema Claude is asked to produce (see AnalysisPrompts). They are kept
 * as Strings here because they flow straight from Claude's response — no
 * semantic processing needed on the server side beyond parsing and storage.
 *
 * bugCategory is duplicated as a typed String so callers can use it for
 * filtering without parsing the full analysisJson themselves.
 */
@Data
@Builder
public class SubmissionAnalysisResponse {

    // ---- Metadata ----
    private Long   submissionId;
    private Long   problemId;
    private String problemName;
    private String language;
    private String verdict;
    private LocalDateTime analyzedAt;

    /**
     * true  — returned from DB cache (no Claude call made)
     * false — freshly generated and now persisted
     */
    private boolean cached;

    // ---- Claude analysis fields ----

    /** 1-2 sentence description of what the submitted code is trying to do. */
    private String summary;

    /**
     * Broad bug category extracted from Claude's response.
     * Values: LOGIC_ERROR | EDGE_CASE | COMPLEXITY | OFF_BY_ONE |
     *         IO_ERROR | OVERFLOW | WRONG_DATA_STRUCTURE | MISREAD_PROBLEM | OTHER
     */
    private String bugCategory;

    /** 2-3 sentence explanation of why the code fails for this verdict. */
    private String rootCause;

    /** Coaching hint toward the fix — does NOT include corrected code. */
    private String fixHint;

    /** How subtle the bug is: OBVIOUS | MODERATE | TRICKY */
    private String subtletyLevel;

    /** Claude's confidence in the analysis: HIGH | MEDIUM | LOW */
    private String confidence;
}
