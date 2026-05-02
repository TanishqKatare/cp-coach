package com.cpcoach.dto;

import com.cpcoach.service.insights.TopicMastery;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Full context snapshot assembled before calling Claude for the weekly summary.
 *
 * Also persisted as contextSnapshotJson on WeeklySummary for post-hoc debugging
 * ("why did Claude write this?") without re-running the queries.
 *
 * dataConfidence is precomputed in Java (not delegated to Claude):
 *   HIGH   — totalSubmissionsInWindow >= 5
 *   MEDIUM — totalSubmissionsInWindow >= 3
 *   LOW    — totalSubmissionsInWindow <  3  (sparse data)
 * Claude is told to output this value verbatim; we parse and store it.
 *
 * hintLevelDistribution: level name → count (e.g. {"NUDGE": 3, "APPROACH": 1}).
 * Using Map rather than List<HintLevelCount> so Jackson serialises cleanly for
 * the contextSnapshotJson field.
 */
@Data
@Builder
public class WeeklySummaryContext {
    private String                username;
    private int                   timeWindowDays;
    private List<TopicMastery>    topWeakTopics;             // all-time mastery, scored, score < 0.5
    private List<RecurringBug>    topRecurringBugs;          // this window
    private List<AttemptedProblem> problemsAttempted;        // this window
    private Map<String, Long>     hintLevelDistribution;     // this window: level name → count
    private NotableSubmission     mostNotableSubmission;      // nullable
    private int                   totalSubmissionsInWindow;
    private String                dataConfidence;            // HIGH | MEDIUM | LOW
}
