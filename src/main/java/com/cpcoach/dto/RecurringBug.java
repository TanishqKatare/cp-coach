package com.cpcoach.dto;

import com.cpcoach.model.BugCategory;
import lombok.Builder;
import lombok.Data;

/**
 * A frequently occurring bug category in the user's recent submission history.
 * Part of InsightsDto.topRecurringBugs (last 30 days, top 3 by count).
 *
 * percentage: this category's share of all submissions in the window,
 *   expressed as a value in [0.0, 100.0]. 0.0 when the window has no submissions.
 */
@Data
@Builder
public class RecurringBug {
    private BugCategory bugCategory;
    private long        count;
    private double      percentage;
}
