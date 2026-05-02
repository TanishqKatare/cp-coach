package com.cpcoach.service.insights;

import com.cpcoach.model.BugCategory;
import com.cpcoach.repository.UserHintAccessRepository;
import com.cpcoach.repository.UserSubmissionAccessRepository;
import com.cpcoach.repository.projection.TopicBugCategoryCount;
import com.cpcoach.repository.projection.TopicDistinctProblems;
import com.cpcoach.repository.projection.TopicHintCount;
import com.cpcoach.repository.projection.TopicSubmissionCount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Computes per-topic mastery scores for a user from accumulated hint and
 * submission history. Scores are computed on-demand — nothing is persisted.
 *
 * ── FORMULA ──
 *
 *   score = clip(1.0
 *               - 0.4 * hint_intensity_norm
 *               - 0.4 * wa_rate
 *               - 0.2 * bug_category_concentration,
 *           0.0, 1.0)
 *
 * where:
 *
 *   hint_intensity_norm = avgLevel / 3.0
 *     avgLevel is the average hint level (NUDGE=1, APPROACH=2, NEAR_SOLUTION=3)
 *     across all hints the user has requested on problems tagged with this topic.
 *     Normalized to [0.33, 1.0] (0.0 if no hints on this tag).
 *     This captures the QUALITY of hint usage — a user always reaching for
 *     NEAR_SOLUTION has intensity 1.0; a nudge-only user has 0.33.
 *
 *   wa_rate = wrongAnswerCount / totalSubmissionCount
 *     Fraction of submissions that were Wrong Answer.
 *     Already in [0.0, 1.0]. Zero when no submissions on this tag.
 *
 *   bug_category_concentration = maxCategoryCount / totalSubmissionCount
 *     Fraction of submissions explained by the single most frequent bug category.
 *     High value (→ 1.0) means the same kind of bug keeps appearing — a systematic
 *     weakness. Already in [0.0, 1.0]. Zero when no submissions on this tag.
 *
 * Weights: 40% hint quality + 40% WA rate + 20% bug repetition.
 * The two larger weights penalise the clearest failure signals equally;
 * bug repetition is secondary but distinguishes a learner who keeps making
 * the same mistake from one who makes diverse mistakes.
 *
 * ── SAMPLE THRESHOLD ──
 *
 * Scores on fewer than SAMPLE_THRESHOLD distinct problems are statistically
 * meaningless and potentially misleading (one lucky solve → score 1.0).
 * When sampleSize < threshold: score = null, insufficientData = true.
 *
 * ── SCHEDULED RECOMPUTATION ──
 *
 * Batch/scheduled recomputation is a Weekend 5+ optimisation. See NOTES.md.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MasteryScorer {

    static final int SAMPLE_THRESHOLD = 3;

    /**
     * Sentinel "all time" cutoff passed to native SQL queries instead of NULL.
     * PostgreSQL cannot infer the type of an untyped NULL parameter in a native
     * query (SQLState 42P18). Passing a date before any real CP data (1970-01-01)
     * is equivalent to "no filter" — all CP activity is from 2010 onwards.
     */
    static final LocalDateTime ALL_TIME_CUTOFF = LocalDateTime.of(1970, 1, 1, 0, 0);

    private final UserSubmissionAccessRepository userSubmissionAccessRepository;
    private final UserHintAccessRepository       userHintAccessRepository;

    /**
     * Compute mastery for every topic the user has touched, within the
     * given time window.
     *
     * @param userId    the authenticated user (enforced by the calling service)
     * @param sinceDays null means all-time; otherwise last N days
     * @return map of tag → TopicMastery, one entry per distinct tag seen
     */
    @Transactional(readOnly = true)
    public Map<String, TopicMastery> computeTopicMastery(Long userId, Integer sinceDays) {

        LocalDateTime cutoff = cutoffOf(sinceDays);

        // --- Gather all data in 4 queries ---

        Map<String, TopicSubmissionCount> subsByTag = index(
                userSubmissionAccessRepository.topicSubmissionCounts(userId, cutoff),
                TopicSubmissionCount::getTag);

        Map<String, TopicHintCount> hintsByTag = index(
                userHintAccessRepository.topicHintCounts(userId, cutoff),
                TopicHintCount::getTag);

        Map<String, Long> distinctProbsByTag = index(
                userSubmissionAccessRepository.distinctProblemCountByTag(userId, cutoff),
                TopicDistinctProblems::getTag)
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                                          e -> e.getValue().getDistinctProblems()));

        // Group per-tag bug rows by tag; ordering within group preserved by LinkedHashMap
        Map<String, List<TopicBugCategoryCount>> bugsByTag =
                userSubmissionAccessRepository.bugCategoryByTag(userId, cutoff)
                        .stream()
                        .collect(Collectors.groupingBy(TopicBugCategoryCount::getTag));

        // --- Union all touched tags ---
        Set<String> allTags = new HashSet<>();
        allTags.addAll(subsByTag.keySet());
        allTags.addAll(hintsByTag.keySet());

        log.debug("MasteryScorer: userId={} sinceDays={} → {} distinct tag(s)", userId, sinceDays, allTags.size());

        return allTags.stream().collect(Collectors.toMap(
                Function.identity(),
                tag -> buildMastery(
                        tag,
                        distinctProbsByTag.getOrDefault(tag, 0L),
                        subsByTag.get(tag),
                        hintsByTag.get(tag),
                        bugsByTag.getOrDefault(tag, List.of()))));
    }

    // -------------------------------------------------------------------------
    // Score computation
    // -------------------------------------------------------------------------

    private TopicMastery buildMastery(String tag,
                                      long sampleSize,
                                      TopicSubmissionCount subs,
                                      TopicHintCount hints,
                                      List<TopicBugCategoryCount> bugRows) {

        BugCategory dominant = dominantBugCategory(bugRows);

        if (sampleSize < SAMPLE_THRESHOLD) {
            return TopicMastery.builder()
                    .tag(tag)
                    .score(null)
                    .sampleSize((int) sampleSize)
                    .dominantBugCategory(dominant)
                    .insufficientData(true)
                    .build();
        }

        // hint_intensity_norm: average hint level (1-3) / 3.0 → [0.0, 1.0]
        // 0.0 when the user has never requested a hint on this topic.
        double hintIntensityNorm = (hints == null || hints.getAvgLevel() == null)
                ? 0.0
                : hints.getAvgLevel() / 3.0;

        // wa_rate: WA submissions / total submissions → [0.0, 1.0]
        // 0.0 when the user has no submissions on this topic.
        double waRate = (subs == null || subs.getCount() == 0)
                ? 0.0
                : (double) subs.getWrongAnswerCount() / subs.getCount();

        // bug_category_concentration: count of dominant bug / total submissions → [0.0, 1.0]
        // High (→ 1.0) means the same bug type keeps recurring — systematic weakness.
        double bugConcentration = computeBugConcentration(bugRows, subs);

        double raw   = 1.0
                - 0.4 * hintIntensityNorm
                - 0.4 * waRate
                - 0.2 * bugConcentration;
        float score  = (float) Math.max(0.0, Math.min(1.0, raw));

        log.trace("Mastery tag='{}' sample={} hintNorm={} waRate={} bugConc={} score={}",
                tag, sampleSize,
                String.format("%.3f", hintIntensityNorm),
                String.format("%.3f", waRate),
                String.format("%.3f", bugConcentration),
                String.format("%.3f", (double) score));

        return TopicMastery.builder()
                .tag(tag)
                .score(score)
                .sampleSize((int) sampleSize)
                .dominantBugCategory(dominant)
                .insufficientData(false)
                .build();
    }

    private double computeBugConcentration(List<TopicBugCategoryCount> bugRows,
                                           TopicSubmissionCount subs) {
        if (bugRows.isEmpty() || subs == null || subs.getCount() == 0) return 0.0;
        long maxCount = bugRows.stream()
                .mapToLong(TopicBugCategoryCount::getCount)
                .max()
                .orElse(0L);
        return (double) maxCount / subs.getCount();
    }

    /**
     * Most frequent BugCategory on this tag.
     * Finds the max in Java — does not rely on SQL ordering surviving groupingBy().
     * Returns null when there are no submission rows for this tag.
     */
    private BugCategory dominantBugCategory(List<TopicBugCategoryCount> bugRows) {
        return bugRows.stream()
                .max(Comparator.comparingLong(TopicBugCategoryCount::getCount))
                .map(b -> {
                    try {
                        return BugCategory.valueOf(b.getBugCategory());
                    } catch (IllegalArgumentException e) {
                        log.warn("MasteryScorer: unrecognised bugCategory value '{}' — ignoring",
                                b.getBugCategory());
                        return null;
                    }
                })
                .orElse(null);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static LocalDateTime cutoffOf(Integer sinceDays) {
        // Never return null — PostgreSQL native queries can't determine the type of a null
        // parameter (SQLState 42P18). Use ALL_TIME_CUTOFF as the "no filter" sentinel.
        return sinceDays == null ? ALL_TIME_CUTOFF : LocalDateTime.now().minusDays(sinceDays);
    }

    /** Build a tag → projection map from a list returned by a repository query. */
    private static <T> Map<String, T> index(List<T> list, Function<T, String> keyMapper) {
        return list.stream().collect(Collectors.toMap(keyMapper, Function.identity()));
    }
}
