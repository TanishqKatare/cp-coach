package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * A problem the user touched (via hints or submissions) within the weekly
 * summary window. Included in WeeklySummaryContext so Claude can reference
 * specific problems by name and topic when writing observations.
 */
@Data
@Builder
public class AttemptedProblem {
    private int          contestId;
    private String       problemIndex;
    private String       name;
    private Integer      rating;      // null for unrated problems
    private List<String> tags;
}
