package com.cpcoach.dto;

import com.cpcoach.service.insights.TopicMastery;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Top-level coaching dashboard for the authenticated user.
 *
 * topWeakTopics: up to 3 topics with mastery score < 0.5, sorted ascending
 *   (weakest first). Empty list when the user has no qualifying topics
 *   (e.g. new account, or all topics score >= 0.5).
 *
 * topRecurringBugs: up to 3 most frequent BugCategories in the last 30 days.
 *   Empty when the user has no submissions in that window.
 *
 * suggestedFocusArea: the single weakest SCORED topic (score can be any value,
 *   not just < 0.5), provided sampleSize >= MasteryScorer.SAMPLE_THRESHOLD.
 *   Null when the user has no scored topics. This is the primary call to action.
 *
 * Counters (totalProblemsAttempted, totalSubmissions, totalHintsRequested)
 * are all-time aggregates from COUNT queries — no entity graphs loaded.
 *
 * lastActiveAt: most recent accessedAt across BOTH junction tables.
 *   Null for a completely new account.
 */
@Data
@Builder
public class InsightsDto {
    private List<TopicMastery> topWeakTopics;
    private List<RecurringBug> topRecurringBugs;
    private TopicMastery       suggestedFocusArea;   // null → no qualifying topic
    private long               totalProblemsAttempted;
    private long               totalSubmissions;
    private long               totalHintsRequested;
    private LocalDateTime      lastActiveAt;          // null → no activity yet
}
