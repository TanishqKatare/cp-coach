package com.cpcoach.controller;

import com.cpcoach.dto.BugPatternsDto;
import com.cpcoach.dto.InsightsDto;
import com.cpcoach.dto.TopicBreakdownDto;
import com.cpcoach.dto.WeeklySummaryDto;
import com.cpcoach.model.User;
import com.cpcoach.security.SecurityUtils;
import com.cpcoach.service.insights.InsightsService;
import com.cpcoach.service.insights.WeeklySummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weakness tracking and coaching insights, all scoped to the authenticated user.
 *
 * Security: every endpoint requires a valid JWT. The userId is resolved from
 * the SecurityContext by SecurityUtils and passed down to the service layer —
 * there is no way to query another user's insights through this controller.
 *
 * Endpoint summary:
 *   GET /api/v1/users/me/insights       — headline metrics + top weak topics + top bugs
 *   GET /api/v1/users/me/topics         — full topic mastery breakdown
 *   GET /api/v1/users/me/bug-patterns   — bug category distribution with 7d/30d trends
 *   GET /api/v1/users/me/weekly-summary — LLM-generated coaching paragraph (cached per week)
 */
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
@Tag(name = "Insights", description = "Weakness tracking, topic mastery, and weekly coaching summary")
public class InsightsController {

    private final InsightsService       insightsService;
    private final WeeklySummaryService  weeklySummaryService;
    private final SecurityUtils         securityUtils;

    // -------------------------------------------------------------------------
    // GET /insights
    // -------------------------------------------------------------------------

    @GetMapping("/insights")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Top-level coaching insights for the authenticated user",
        description = """
            Returns headline coaching data assembled from the user's full history:

            - topWeakTopics: up to 3 topics scoring below 0.5 on the mastery formula \
            (score = 0 is worst, 1 is perfect). Topics with fewer than 3 distinct \
            problems attempted are excluded as INSUFFICIENT_DATA.
            - topRecurringBugs: up to 3 most-frequent bug categories from the last 30 days.
            - suggestedFocusArea: the single weakest scored topic regardless of score value \
            — always populated if any topic has enough data, even when all scores exceed 0.5.
            - Lifetime counts: totalProblemsAttempted, totalSubmissions, totalHintsRequested.
            - lastActiveAt: most recent hint or submission access timestamp.

            All data is computed via fast SQL aggregations — no entity graphs loaded.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Insights computed",
                content = @Content(schema = @Schema(implementation = InsightsDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated",
                content = @Content)
        }
    )
    public ResponseEntity<InsightsDto> getInsights() {
        User user = resolveUser();
        return ResponseEntity.ok(insightsService.getInsights(user.getId()));
    }

    // -------------------------------------------------------------------------
    // GET /topics
    // -------------------------------------------------------------------------

    @GetMapping("/topics")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Full topic mastery breakdown across all attempted topics",
        description = """
            Returns all topics the user has touched (via hints or submissions), \
            ordered by mastery score ascending so the weakest topics appear first.

            Mastery score formula (0 = worst, 1 = best):
              score = 1 - 0.4 * (avgHintLevel / 3) - 0.4 * waRate - 0.2 * bugConcentration

            Topics with fewer than 3 distinct problems attempted are marked \
            insufficientData=true and scored null; they appear at the end of the list, \
            sorted alphabetically by tag.

            Useful for: exploring the full profile rather than just the top 3 weak topics \
            returned by /insights.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Topic breakdown",
                content = @Content(schema = @Schema(implementation = TopicBreakdownDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated",
                content = @Content)
        }
    )
    public ResponseEntity<TopicBreakdownDto> getTopicBreakdown() {
        User user = resolveUser();
        return ResponseEntity.ok(insightsService.getTopicBreakdown(user.getId()));
    }

    // -------------------------------------------------------------------------
    // GET /bug-patterns
    // -------------------------------------------------------------------------

    @GetMapping("/bug-patterns")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Bug category distribution with trend data",
        description = """
            Returns per-bug-category statistics across three time windows:
            7 days, 30 days, and all time.

            Trend (UP / DOWN / STABLE) compares the 7-day rate against the 30-day \
            baseline using integer arithmetic: UP means the last 7 days are running \
            more than 4× the 30-day average, DOWN means less than 4×.

            Also returns mostCommonBugCategoryByTopic: the dominant bug category for \
            each topic the user has touched, useful for identifying which topics \
            trigger which kinds of mistakes.

            Bug categories with zero occurrences in all windows are still included \
            in the distribution map (count = 0, trend = STABLE) for a complete view.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Bug pattern analysis",
                content = @Content(schema = @Schema(implementation = BugPatternsDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated",
                content = @Content)
        }
    )
    public ResponseEntity<BugPatternsDto> getBugPatterns() {
        User user = resolveUser();
        return ResponseEntity.ok(insightsService.getBugPatterns(user.getId()));
    }

    // -------------------------------------------------------------------------
    // GET /weekly-summary
    // -------------------------------------------------------------------------

    @GetMapping("/weekly-summary")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "LLM-generated weekly coaching summary",
        description = """
            Returns a personalised coaching summary written by Claude, covering:
            - A direct greeting addressing the user by name.
            - 1-2 paragraphs of observations grounded in actual activity data: \
            topics struggled with, recurring bugs, problems attempted, hint usage.
            - One concrete suggestion for the coming week.
            - dataConfidence (HIGH / MEDIUM / LOW) based on submission count in the window:
              HIGH ≥ 5 submissions, MEDIUM ≥ 3, LOW < 3.

            Caching: one summary is stored per user per ISO week. Subsequent calls \
            within the same week return the cached result instantly (cached=true) \
            with no Claude API call. Use ?regenerate=true to force a fresh generation \
            and overwrite the stored summary.

            Sparse data: when fewer than 3 submissions are present, Claude is \
            instructed not to fabricate observations — it writes a brief honest \
            acknowledgment of low activity instead.

            On Claude API failure the endpoint returns 502.""",
        responses = {
            @ApiResponse(responseCode = "200",
                description = "Weekly summary (cached or freshly generated)",
                content = @Content(schema = @Schema(implementation = WeeklySummaryDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated",
                content = @Content),
            @ApiResponse(responseCode = "502",
                description = "Claude API call failed — upstream error",
                content = @Content)
        }
    )
    public ResponseEntity<WeeklySummaryDto> getWeeklySummary(
            @Parameter(
                description = "Force fresh generation and overwrite the cached summary for this ISO week.",
                example    = "true")
            @RequestParam(name = "regenerate", defaultValue = "false") boolean regenerate) {

        User user = resolveUser();
        return ResponseEntity.ok(
                weeklySummaryService.getWeeklySummary(user.getId(), user.getUsername(), regenerate));
    }

    // -------------------------------------------------------------------------
    // Shared helper
    // -------------------------------------------------------------------------

    /**
     * Resolve the current authenticated user. Never returns null — if the JWT
     * filter passed the request through but the principal can't be resolved,
     * something is very wrong with the security configuration.
     *
     * In practice the JWT filter rejects unauthenticated requests with 401 before
     * this is called, so the orElseThrow path is a defensive last resort.
     */
    private User resolveUser() {
        return securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException(
                        "No authenticated user in SecurityContext — " +
                        "endpoint should have been protected by the JWT filter."));
    }
}
