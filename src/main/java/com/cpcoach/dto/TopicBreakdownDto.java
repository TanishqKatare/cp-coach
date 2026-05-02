package com.cpcoach.dto;

import com.cpcoach.service.insights.TopicMastery;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Full topic-level mastery breakdown for the authenticated user.
 *
 * topics: all Codeforces problem tags the user has touched, ordered:
 *   1. Scored topics (insufficientData = false), ascending by score (weakest first).
 *   2. INSUFFICIENT_DATA topics (insufficientData = true), alphabetical by tag.
 *
 * Clients should check insufficientData before rendering a score bar.
 * A null score with insufficientData = true means "not enough problems
 * attempted on this topic to produce a meaningful score" (threshold: 3 problems).
 */
@Data
@Builder
public class TopicBreakdownDto {
    private List<TopicMastery> topics;
}
