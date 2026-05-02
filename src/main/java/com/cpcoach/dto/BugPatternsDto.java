package com.cpcoach.dto;

import com.cpcoach.model.BugCategory;
import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Bug pattern analysis for the authenticated user.
 *
 * bugCategoryDistribution: one entry per BugCategory the user has triggered
 *   across any time window. Categories with zero occurrences in all windows
 *   are omitted. Entries appear in BugCategory enum declaration order for
 *   deterministic JSON output.
 *
 * mostCommonBugCategoryByTopic: for each Codeforces tag the user has submitted
 *   code on, the BugCategory that appears most frequently.
 *   Keys are tag strings (e.g. "dp", "graphs"). Tags where the user has only
 *   requested hints (no submissions) are absent.
 *   Null dominant category values are excluded from the map.
 */
@Data
@Builder
public class BugPatternsDto {
    private Map<BugCategory, BugStats> bugCategoryDistribution;
    private Map<String, BugCategory>   mostCommonBugCategoryByTopic;
}
