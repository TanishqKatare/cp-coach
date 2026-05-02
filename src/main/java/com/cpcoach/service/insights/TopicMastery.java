package com.cpcoach.service.insights;

import com.cpcoach.model.BugCategory;
import lombok.Builder;
import lombok.Data;

/**
 * In-memory mastery model for a single Codeforces problem topic (tag).
 * Not persisted — computed on demand by MasteryScorer.
 *
 * score: float in [0.0, 1.0]; 0 = weakest, 1 = strongest.
 *   Null when insufficientData = true (sampleSize < threshold).
 *   Serialises as JSON null, which the API layer surfaces as the INSUFFICIENT_DATA signal.
 *
 * sampleSize: number of distinct problems the user has touched on this tag
 *   across BOTH hints and submissions (union, not sum).
 *
 * dominantBugCategory: the most frequent BugCategory across the user's
 *   submissions on problems tagged with this topic. Null when the user has
 *   no submissions on this tag (hint-only evidence).
 *
 * insufficientData: true when sampleSize < MasteryScorer.SAMPLE_THRESHOLD (3).
 *   Exposed in API responses so clients can display a "not enough data" indicator
 *   rather than showing a misleading score.
 */
@Data
@Builder
public class TopicMastery {
    private String      tag;
    private Float       score;                  // null → INSUFFICIENT_DATA
    private int         sampleSize;
    private BugCategory dominantBugCategory;    // null → no submissions on this tag
    private boolean     insufficientData;
}
