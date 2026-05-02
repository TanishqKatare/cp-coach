package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Frequency counts and trend for a single BugCategory across three time windows.
 * Part of BugPatternsDto.bugCategoryDistribution.
 *
 * trend: whether this bug is becoming more or less common recently.
 *   See BugTrend for the exact comparison rule (7d count vs 30d/4 baseline).
 */
@Data
@Builder
public class BugStats {
    private long     count7d;
    private long     count30d;
    private long     countAllTime;
    private BugTrend trend;
}
