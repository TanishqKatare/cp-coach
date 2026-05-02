package com.cpcoach.service.insights;

import com.cpcoach.dto.BugPatternsDto;
import com.cpcoach.dto.BugStats;
import com.cpcoach.dto.BugTrend;
import com.cpcoach.dto.InsightsDto;
import com.cpcoach.dto.RecurringBug;
import com.cpcoach.dto.TopicBreakdownDto;
import com.cpcoach.model.BugCategory;
import com.cpcoach.repository.UserHintAccessRepository;
import com.cpcoach.repository.UserRepository;
import com.cpcoach.repository.UserSubmissionAccessRepository;
import com.cpcoach.repository.projection.BugCategoryCount;
import com.cpcoach.repository.projection.TopicBugCategoryCount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Aggregates accumulated user history into three insight views.
 *
 * Security contract: userId is resolved from the JWT by the controller via
 * SecurityUtils and passed here. The service itself performs no security
 * check — it trusts the userId it receives. No method accepts a userId that
 * hasn't been validated against the active SecurityContext by the caller.
 *
 * Query budget per endpoint:
 *   getInsights       — 4 (mastery) + 1 (bugs 30d) + 3 (counts) + 1 (lastActive) = 9
 *   getTopicBreakdown — 4 (mastery)
 *   getBugPatterns    — 3 (bugs 7d/30d/all) + 1 (bugsByTag for dominant) = 4
 *
 * All queries are fast SQL aggregations — no entity graphs loaded.
 * Not cached: the plan defers caching to Weekend 5+ (only the LLM summary is cached).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InsightsService {

    private static final int TOP_N_WEAK_TOPICS    = 3;
    private static final int TOP_N_RECURRING_BUGS = 3;
    private static final int RECENT_BUGS_DAYS     = 30;

    private final MasteryScorer                    masteryScorer;
    private final UserSubmissionAccessRepository   userSubmissionAccessRepository;
    private final UserHintAccessRepository         userHintAccessRepository;
    private final UserRepository                   userRepository;

    // -------------------------------------------------------------------------
    // GET /api/v1/users/me/insights
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public InsightsDto getInsights(Long userId) {

        // All-time mastery — 4 queries inside MasteryScorer
        Map<String, TopicMastery> mastery = masteryScorer.computeTopicMastery(userId, null);

        // Weak topics: scored + score < 0.5, ascending (weakest first), top 3
        List<TopicMastery> weakTopics = mastery.values().stream()
                .filter(tm -> !tm.isInsufficientData() && tm.getScore() < 0.5f)
                .sorted(Comparator.comparingDouble(tm -> (double) tm.getScore()))
                .limit(TOP_N_WEAK_TOPICS)
                .collect(Collectors.toList());

        // Suggested focus: single weakest SCORED topic regardless of score value.
        // If a user has no topic below 0.5, their weakest above 0.5 is still the focus.
        TopicMastery suggested = mastery.values().stream()
                .filter(tm -> !tm.isInsufficientData())
                .min(Comparator.comparingDouble(tm -> (double) tm.getScore()))
                .orElse(null);

        // Bug frequency — last 30 days
        LocalDateTime cutoff30d = LocalDateTime.now().minusDays(RECENT_BUGS_DAYS);
        List<BugCategoryCount> bugCounts =
                userSubmissionAccessRepository.bugCategoryFrequency(userId, cutoff30d);
        long totalInWindow = bugCounts.stream().mapToLong(BugCategoryCount::getCount).sum();

        List<RecurringBug> topBugs = bugCounts.stream()
                .limit(TOP_N_RECURRING_BUGS)
                .map(bc -> RecurringBug.builder()
                        .bugCategory(bc.getCategory())
                        .count(bc.getCount())
                        .percentage(totalInWindow == 0 ? 0.0
                                : (double) bc.getCount() / totalInWindow * 100.0)
                        .build())
                .collect(Collectors.toList());

        return InsightsDto.builder()
                .topWeakTopics(weakTopics)
                .topRecurringBugs(topBugs)
                .suggestedFocusArea(suggested)
                .totalProblemsAttempted(
                        userRepository.countDistinctProblemsAttemptedByUserId(userId))
                .totalSubmissions(
                        userSubmissionAccessRepository.countByUserId(userId))
                .totalHintsRequested(
                        userHintAccessRepository.countByUserId(userId))
                .lastActiveAt(
                        userRepository.findLastActiveAtByUserId(userId))
                .build();
    }

    // -------------------------------------------------------------------------
    // GET /api/v1/users/me/topics
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public TopicBreakdownDto getTopicBreakdown(Long userId) {

        Map<String, TopicMastery> mastery = masteryScorer.computeTopicMastery(userId, null);

        // Scored topics first, ascending by score (weakest first)
        List<TopicMastery> scored = mastery.values().stream()
                .filter(tm -> !tm.isInsufficientData())
                .sorted(Comparator.comparingDouble(tm -> (double) tm.getScore()))
                .collect(Collectors.toList());

        // INSUFFICIENT_DATA topics at the end, alphabetically
        List<TopicMastery> unscored = mastery.values().stream()
                .filter(TopicMastery::isInsufficientData)
                .sorted(Comparator.comparing(TopicMastery::getTag))
                .collect(Collectors.toList());

        List<TopicMastery> all = new ArrayList<>(scored);
        all.addAll(unscored);

        return TopicBreakdownDto.builder().topics(all).build();
    }

    // -------------------------------------------------------------------------
    // GET /api/v1/users/me/bug-patterns
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public BugPatternsDto getBugPatterns(Long userId) {

        // Three time windows for trend computation (3 queries)
        LocalDateTime cutoff7d  = LocalDateTime.now().minusDays(7);
        LocalDateTime cutoff30d = LocalDateTime.now().minusDays(30);

        Map<BugCategory, Long> counts7d  = toCategoryCountMap(
                userSubmissionAccessRepository.bugCategoryFrequency(userId, cutoff7d));
        Map<BugCategory, Long> counts30d = toCategoryCountMap(
                userSubmissionAccessRepository.bugCategoryFrequency(userId, cutoff30d));
        Map<BugCategory, Long> countsAll = toCategoryCountMap(
                userSubmissionAccessRepository.bugCategoryFrequency(userId, MasteryScorer.ALL_TIME_CUTOFF));

        // Union of all categories that appear in any window
        Set<BugCategory> activeCats = new HashSet<>();
        activeCats.addAll(counts7d.keySet());
        activeCats.addAll(counts30d.keySet());
        activeCats.addAll(countsAll.keySet());

        // Build distribution in BugCategory enum declaration order (deterministic JSON)
        Map<BugCategory, BugStats> distribution = new LinkedHashMap<>();
        for (BugCategory cat : BugCategory.values()) {
            if (!activeCats.contains(cat)) continue;
            long c7   = counts7d.getOrDefault(cat, 0L);
            long c30  = counts30d.getOrDefault(cat, 0L);
            long cAll = countsAll.getOrDefault(cat, 0L);
            distribution.put(cat, BugStats.builder()
                    .count7d(c7)
                    .count30d(c30)
                    .countAllTime(cAll)
                    .trend(computeTrend(c7, c30))
                    .build());
        }

        // Most common bug per topic — 1 query, Java max() per tag
        // Avoids re-running the full MasteryScorer (4 queries) just for dominant categories.
        Map<String, BugCategory> mostCommonByTopic =
                dominantBugCategoryByTag(userId);

        return BugPatternsDto.builder()
                .bugCategoryDistribution(distribution)
                .mostCommonBugCategoryByTopic(mostCommonByTopic)
                .build();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Trend rule: is this bug category appearing more or less than the
     * 7-day baseline implied by the 30-day count?
     *
     * Expected 7d count if uniform over 30d = count30d / 4.
     * Integer comparison: count7d * 4 vs count30d avoids floating point.
     * STABLE when there is no 30-day data (new account or no submissions).
     */
    private static BugTrend computeTrend(long count7d, long count30d) {
        if (count30d == 0) return BugTrend.STABLE;
        if (count7d * 4 > count30d) return BugTrend.UP;
        if (count7d * 4 < count30d) return BugTrend.DOWN;
        return BugTrend.STABLE;
    }

    /**
     * One targeted query for mostCommonBugCategoryByTopic — avoids running the
     * full MasteryScorer (4 queries) just to get dominant categories.
     * Returns tag → BugCategory for tags where the user has submission data.
     */
    private Map<String, BugCategory> dominantBugCategoryByTag(Long userId) {
        // Pass ALL_TIME_CUTOFF, not null — native SQL can't infer the type of a null parameter.
        List<TopicBugCategoryCount> rows =
                userSubmissionAccessRepository.bugCategoryByTag(userId, MasteryScorer.ALL_TIME_CUTOFF);

        // For each tag, find the row with the highest count
        Map<String, TopicBugCategoryCount> maxByTag = new LinkedHashMap<>();
        for (TopicBugCategoryCount row : rows) {
            maxByTag.merge(row.getTag(), row,
                    (existing, current) -> current.getCount() > existing.getCount()
                            ? current : existing);
        }

        Map<String, BugCategory> result = new LinkedHashMap<>();
        for (Map.Entry<String, TopicBugCategoryCount> entry : maxByTag.entrySet()) {
            try {
                result.put(entry.getKey(),
                        BugCategory.valueOf(entry.getValue().getBugCategory()));
            } catch (IllegalArgumentException e) {
                log.warn("InsightsService: unrecognised bugCategory '{}' for tag '{}' — skipping",
                        entry.getValue().getBugCategory(), entry.getKey());
            }
        }
        return result;
    }

    private static Map<BugCategory, Long> toCategoryCountMap(List<BugCategoryCount> rows) {
        // EnumMap for O(1) lookup and natural enum ordering
        Map<BugCategory, Long> map = new EnumMap<>(BugCategory.class);
        rows.forEach(r -> map.put(r.getCategory(), r.getCount()));
        return map;
    }
}
