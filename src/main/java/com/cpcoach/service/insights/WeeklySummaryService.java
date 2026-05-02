package com.cpcoach.service.insights;

import com.cpcoach.client.ClaudeClient;
import com.cpcoach.dto.AttemptedProblem;
import com.cpcoach.dto.NotableSubmission;
import com.cpcoach.dto.RecurringBug;
import com.cpcoach.dto.WeeklySummaryContext;
import com.cpcoach.dto.WeeklySummaryDto;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Submission;
import com.cpcoach.model.WeeklySummary;
import com.cpcoach.repository.ProblemRepository;
import com.cpcoach.repository.SubmissionRepository;
import com.cpcoach.repository.UserHintAccessRepository;
import com.cpcoach.repository.UserSubmissionAccessRepository;
import com.cpcoach.repository.WeeklySummaryRepository;
import com.cpcoach.repository.projection.BugCategoryCount;
import com.cpcoach.repository.projection.HintLevelCount;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Orchestrates the weekly coaching summary:
 *   1. Cache check — return stored summary if one exists for this (user, ISO week).
 *   2. Assemble WeeklySummaryContext from accumulated history (several fast queries).
 *   3. Call ClaudeClient.generateWeeklySummary — the only LLM call in this flow.
 *   4. Persist the result (upsert — one row per user per week).
 *   5. Return WeeklySummaryDto to the controller.
 *
 * Caching policy:
 *   - Cache key: (userId, isoYearWeek).
 *   - Hit: return stored summary immediately, no Claude call.
 *   - Miss or ?regenerate=true: generate fresh, upsert the stored row.
 *   - On regenerate: the existing row is updated in place; no row history is kept.
 *     Audit log of regenerations is a Weekend 5+ concern.
 *
 * Security contract: userId resolved by the controller from the JWT.
 * This service trusts the userId it receives.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WeeklySummaryService {

    private static final int DEFAULT_WINDOW_DAYS  = 7;
    private static final int TOP_N_WEAK_TOPICS    = 3;
    private static final int TOP_N_RECURRING_BUGS = 3;

    private final MasteryScorer                    masteryScorer;
    private final UserSubmissionAccessRepository   userSubmissionAccessRepository;
    private final UserHintAccessRepository         userHintAccessRepository;
    private final ProblemRepository                problemRepository;
    private final SubmissionRepository             submissionRepository;
    private final WeeklySummaryRepository          weeklySummaryRepository;
    private final ClaudeClient                     claudeClient;
    private final ObjectMapper                     objectMapper;

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    @Transactional
    public WeeklySummaryDto getWeeklySummary(Long userId, String username, boolean regenerate) {

        String isoYearWeek = currentIsoYearWeek();

        // Cache hit
        if (!regenerate) {
            Optional<WeeklySummary> cached =
                    weeklySummaryRepository.findByUserIdAndIsoYearWeek(userId, isoYearWeek);
            if (cached.isPresent()) {
                log.debug("WeeklySummary cache HIT for userId={} week={}", userId, isoYearWeek);
                return toDto(cached.get(), true);
            }
        }

        log.debug("WeeklySummary {} for userId={} week={}",
                regenerate ? "REGENERATE" : "cache MISS", userId, isoYearWeek);

        // Build context and call Claude
        WeeklySummaryContext context = buildContext(userId, username, DEFAULT_WINDOW_DAYS);
        WeeklySummaryDto     dto     = claudeClient.generateWeeklySummary(context, isoYearWeek);

        // Upsert: update existing row or insert new one
        upsert(userId, isoYearWeek, context, dto);

        return dto;
    }

    // -------------------------------------------------------------------------
    // Context assembly
    // -------------------------------------------------------------------------

    private WeeklySummaryContext buildContext(Long userId, String username, int windowDays) {

        LocalDateTime cutoff = LocalDateTime.now().minusDays(windowDays);

        // --- Weak topics from all-time mastery (4 queries inside MasteryScorer) ---
        Map<String, TopicMastery> allMastery = masteryScorer.computeTopicMastery(userId, null);
        List<TopicMastery> topWeakTopics = allMastery.values().stream()
                .filter(tm -> !tm.isInsufficientData() && tm.getScore() < 0.5f)
                .sorted(Comparator.comparingDouble(tm -> (double) tm.getScore()))
                .limit(TOP_N_WEAK_TOPICS)
                .collect(Collectors.toList());

        // --- Recurring bugs in window (1 query) ---
        List<BugCategoryCount> bugCounts =
                userSubmissionAccessRepository.bugCategoryFrequency(userId, cutoff);
        long totalInWindow = bugCounts.stream().mapToLong(BugCategoryCount::getCount).sum();
        List<RecurringBug> recurringBugs = bugCounts.stream()
                .limit(TOP_N_RECURRING_BUGS)
                .map(bc -> RecurringBug.builder()
                        .bugCategory(bc.getCategory())
                        .count(bc.getCount())
                        .percentage(totalInWindow == 0 ? 0.0
                                : (double) bc.getCount() / totalInWindow * 100.0)
                        .build())
                .collect(Collectors.toList());

        // --- Problems attempted in window (2 queries: IDs + batch load with tags) ---
        List<Long> problemIds =
                userSubmissionAccessRepository.findDistinctProblemIdsInWindow(userId, cutoff);
        List<AttemptedProblem> problemsAttempted = problemIds.isEmpty()
                ? List.of()
                : problemRepository.findByIdIn(problemIds).stream()
                        .map(this::toAttemptedProblem)
                        .collect(Collectors.toList());

        // --- Hint level distribution in window (1 query) ---
        List<HintLevelCount> hintCounts =
                userHintAccessRepository.hintLevelDistribution(userId, cutoff);
        // Map to String keys for clean JSON serialisation in contextSnapshotJson
        Map<String, Long> hintDist = new LinkedHashMap<>();
        for (HintLevelCount hlc : hintCounts) {
            hintDist.put(hlc.getLevel().name(), hlc.getCount());
        }

        // --- Most notable submission in window (1-2 queries) ---
        NotableSubmission notable = buildNotableSubmission(userId, cutoff);

        // --- dataConfidence — precomputed, not delegated to Claude ---
        int submissionsInWindow = (int) totalInWindow;
        String dataConfidence = computeDataConfidence(submissionsInWindow);

        return WeeklySummaryContext.builder()
                .username(username)
                .timeWindowDays(windowDays)
                .topWeakTopics(topWeakTopics)
                .topRecurringBugs(recurringBugs)
                .problemsAttempted(problemsAttempted)
                .hintLevelDistribution(hintDist)
                .mostNotableSubmission(notable)
                .totalSubmissionsInWindow(submissionsInWindow)
                .dataConfidence(dataConfidence)
                .build();
    }

    // -------------------------------------------------------------------------
    // Most notable submission
    // -------------------------------------------------------------------------

    /**
     * Finds the submission with the highest SubtletyLevel in the window,
     * then loads the full entity to extract the rootCause from the analysis JSON.
     * Returns null when there are no qualifying submissions.
     */
    private NotableSubmission buildNotableSubmission(Long userId, LocalDateTime cutoff) {
        Optional<Long> submissionId =
                userSubmissionAccessRepository.findMostNotableSubmissionId(userId, cutoff);
        if (submissionId.isEmpty()) return null;

        return submissionRepository.findById(submissionId.get())
                .map(s -> NotableSubmission.builder()
                        .submissionId(s.getId())
                        .contestId(s.getProblem().getContestId())
                        .problemIndex(s.getProblem().getProblemIndex())
                        .problemName(s.getProblem().getName())
                        .verdict(s.getVerdict().name())
                        .bugCategory(s.getBugCategory().name())
                        .subtletyLevel(s.getSubtletyLevel() != null
                                ? s.getSubtletyLevel().name()
                                : "UNKNOWN")
                        .rootCause(extractRootCause(s))
                        .build())
                .orElse(null);
    }

    /**
     * Extract the rootCause field from the stored analysis JSON.
     * Best-effort: returns null on any parse failure rather than crashing —
     * a missing rootCause degrades the prompt context but doesn't break the call.
     */
    private String extractRootCause(Submission s) {
        try {
            JsonNode node = objectMapper.readTree(s.getAnalysis());
            JsonNode rc   = node.get("rootCause");
            return (rc == null || rc.isNull()) ? null : rc.asText().strip();
        } catch (Exception e) {
            log.warn("WeeklySummaryService: failed to extract rootCause from submission {}: {}",
                    s.getId(), e.getMessage());
            return null;
        }
    }

    // -------------------------------------------------------------------------
    // Upsert
    // -------------------------------------------------------------------------

    /**
     * Update the existing row if one already exists for (userId, isoYearWeek),
     * insert a new row otherwise. One row per user per week — regenerate
     * overwrites, not appends.
     */
    private void upsert(Long userId, String isoYearWeek,
                         WeeklySummaryContext context, WeeklySummaryDto dto) {

        String snapshotJson = serializeContext(context);
        LocalDateTime now   = LocalDateTime.now();

        WeeklySummary entity = weeklySummaryRepository
                .findByUserIdAndIsoYearWeek(userId, isoYearWeek)
                .orElseGet(() -> WeeklySummary.builder()
                        .userId(userId)
                        .isoYearWeek(isoYearWeek)
                        .build());

        entity.setGreeting(dto.getGreeting());
        entity.setObservations(dto.getObservations());
        entity.setSuggestion(dto.getSuggestion());
        entity.setDataConfidence(dto.getDataConfidence());
        entity.setGeneratedAt(now);
        entity.setContextSnapshotJson(snapshotJson);

        weeklySummaryRepository.save(entity);
        log.debug("WeeklySummary upserted for userId={} week={}", userId, isoYearWeek);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * ISO 8601 week key for today, e.g. "2026-W18".
     * Uses ISO week rules: week starts Monday, week 1 contains the first Thursday.
     */
    static String currentIsoYearWeek() {
        LocalDate today = LocalDate.now();
        int week = today.get(WeekFields.ISO.weekOfWeekBasedYear());
        int year = today.get(WeekFields.ISO.weekBasedYear());
        return String.format("%d-W%02d", year, week);
    }

    private static String computeDataConfidence(int submissionsInWindow) {
        if (submissionsInWindow >= 5) return "HIGH";
        if (submissionsInWindow >= 3) return "MEDIUM";
        return "LOW";
    }

    private AttemptedProblem toAttemptedProblem(Problem p) {
        return AttemptedProblem.builder()
                .contestId(p.getContestId())
                .problemIndex(p.getProblemIndex())
                .name(p.getName())
                .rating(p.getRating())
                .tags(p.getTags())
                .build();
    }

    private WeeklySummaryDto toDto(WeeklySummary entity, boolean cached) {
        return WeeklySummaryDto.builder()
                .greeting(entity.getGreeting())
                .observations(entity.getObservations())
                .suggestion(entity.getSuggestion())
                .dataConfidence(entity.getDataConfidence())
                .isoYearWeek(entity.getIsoYearWeek())
                .generatedAt(entity.getGeneratedAt())
                .cached(cached)
                .build();
    }

    private String serializeContext(WeeklySummaryContext context) {
        try {
            return objectMapper.writeValueAsString(context);
        } catch (JsonProcessingException e) {
            log.warn("WeeklySummaryService: failed to serialise context snapshot — storing null: {}",
                    e.getMessage());
            return null;
        }
    }
}
