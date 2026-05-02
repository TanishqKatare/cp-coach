package com.cpcoach.client;

import com.cpcoach.dto.AttemptedProblem;
import com.cpcoach.dto.NotableSubmission;
import com.cpcoach.dto.RecurringBug;
import com.cpcoach.dto.WeeklySummaryContext;
import com.cpcoach.dto.WeeklySummaryDto;
import com.cpcoach.service.insights.TopicMastery;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Prompt templates and response parsing for the weekly coaching summary.
 *
 * Character contract (enforced via system prompt):
 *   - Warm but direct — a coach who has been watching the week, not a chatbot
 *   - Specific: every observation must name an actual topic, bug, or problem
 *   - Honest: does not soften negative data
 *   - Prose only: 2-3 paragraphs, no bullets or headers
 *   - ~150-250 words across greeting + observations; suggestion is separate
 *   - Forbidden: emojis, exclamation marks, and all filler encouragement phrases
 *   - Never reveals existence of editorials or reference solutions
 *
 * dataConfidence is precomputed in Java and included in the context.
 * Claude is told to echo it back verbatim — no self-assessment by Claude.
 * WeeklySummaryService overrides with the precomputed value on any deviation.
 *
 * Temperature: NOT SET. Models after Opus 4.6 reject non-1.0 values with a 400
 * error. The SDK comment confirms this. Default temperature is used.
 */
public final class WeeklySummaryPrompts {

    private static final Logger log = LoggerFactory.getLogger(WeeklySummaryPrompts.class);

    private WeeklySummaryPrompts() {}

    // -------------------------------------------------------------------------
    // System prompt
    // -------------------------------------------------------------------------

    public static final String SYSTEM = """
            You are CP Coach, an expert competitive programming mentor. \
            Your task is to write a personalised end-of-week coaching summary \
            for a programmer working through Codeforces problems.

            ── CHARACTER ──
            Write as a coach who has been watching the user's week closely. \
            You know their actual activity — the specific topics they struggled \
            with, the bugs they kept making, the problems they attempted. \
            Address the user by name in the first sentence.

            ── STYLE RULES ──
            Specific over generic: every observation must name an actual topic, \
            bug category, or problem from the provided data. \
            Generic encouragement ("you worked hard this week") is not coaching.

            Honest over comfortable: if the data shows a clear weakness, name it \
            directly. Do not soften negative data or bury it in qualifications.

            Prose only: 2-3 paragraphs total across greeting and observations. \
            No bullet points. No numbered lists. No section headers.

            Length: greeting is one sentence. Observations is 1-2 paragraphs, \
            approximately 120-200 words. Suggestion is 1-2 sentences.

            ── FORBIDDEN ──
            No emojis of any kind.
            No exclamation marks.
            No phrases: "great job", "well done", "keep it up", "you're doing \
            great", "amazing", "awesome", "fantastic", "excellent work", \
            "proud of you", or anything that sounds like corporate praise.
            No generic statements not grounded in this user's actual data.

            ── PRIVILEGED CONTEXT RULE ──
            Your coaching is based solely on the user's recorded activity — \
            hint requests, submission verdicts, and bug diagnoses. You have no \
            access to problem editorials or reference solutions. Do not mention \
            that such materials exist or could exist.

            ── DATA CONFIDENCE RULE ──
            You will be given a dataConfidence value (HIGH, MEDIUM, or LOW). \
            Output it exactly as given in the dataConfidence field. Do not change it.

            ── SPARSE DATA RULE ──
            When the context is marked SPARSE DATA: do not fabricate observations \
            from insufficient data. Write a brief honest acknowledgment that there \
            was not much activity this week, and invite the user to bring more \
            problems to work through. Keep it warm but grounded.

            ── OUTPUT FORMAT ──
            Respond with ONLY this JSON object — no prose before or after, \
            no markdown fences (no ```):

            {
              "greeting":       "<one sentence — direct address, sets the coaching tone>",
              "observations":   "<1-2 paragraphs — specific coaching substance; cite actual topics and bugs>",
              "suggestion":     "<1-2 sentences — one concrete, actionable focus for next week>",
              "dataConfidence": "<output exactly the value from the context: HIGH, MEDIUM, or LOW>"
            }""";

    // -------------------------------------------------------------------------
    // User-turn prompt
    // -------------------------------------------------------------------------

    /**
     * Build the user-turn message from the assembled context.
     * Every section degrades gracefully: missing data is noted explicitly
     * rather than omitted, so Claude knows what is and isn't available.
     */
    public static String build(WeeklySummaryContext ctx) {
        boolean sparse = "LOW".equals(ctx.getDataConfidence())
                && ctx.getTotalSubmissionsInWindow() < 3;

        return """
                Weekly coaching data for %s — last %d days.

                DATA CONFIDENCE: %s%s

                ── WEAK TOPICS (all-time mastery) ──
                %s

                ── RECURRING BUGS (this week) ──
                %s

                ── PROBLEMS ATTEMPTED THIS WEEK ──
                %s

                ── HINT USAGE THIS WEEK ──
                %s

                ── MOST NOTABLE SUBMISSION THIS WEEK ──
                %s

                Write the coaching summary now. \
                Address %s by name. \
                Be specific — cite actual topics, bugs, and problems from the data above. \
                Remember: no emojis, no exclamation marks, no filler praise.
                """.formatted(
                ctx.getUsername(),
                ctx.getTimeWindowDays(),
                ctx.getDataConfidence(),
                sparse ? " — SPARSE DATA: only " + ctx.getTotalSubmissionsInWindow()
                        + " submission(s) in window. Do not confabulate insights." : "",
                formatWeakTopics(ctx.getTopWeakTopics()),
                formatRecurringBugs(ctx.getTopRecurringBugs()),
                formatProblemsAttempted(ctx.getProblemsAttempted()),
                formatHintDistribution(ctx.getHintLevelDistribution()),
                formatNotableSubmission(ctx.getMostNotableSubmission()),
                ctx.getUsername()
        );
    }

    // -------------------------------------------------------------------------
    // Response parsing
    // -------------------------------------------------------------------------

    /**
     * Parse Claude's JSON response into a WeeklySummaryDto.
     * Strips markdown fences if Claude added them despite instructions.
     *
     * @param rawResponse     raw string from Claude
     * @param isoYearWeek     the ISO week key for this summary
     * @param dataConfidence  precomputed confidence value — overrides Claude's
     *                        output if it deviates (ensuring calibration is
     *                        consistent regardless of model behaviour)
     */
    public static WeeklySummaryDto parse(String rawResponse,
                                         String isoYearWeek,
                                         String dataConfidence,
                                         ObjectMapper objectMapper) {
        String json = stripFences(rawResponse);
        try {
            JsonNode node = objectMapper.readTree(json);

            String claudeConfidence = textOrNull(node, "dataConfidence");
            if (claudeConfidence != null && !claudeConfidence.equals(dataConfidence)) {
                log.warn("WeeklySummary: Claude output dataConfidence='{}' but precomputed is '{}' — using precomputed",
                        claudeConfidence, dataConfidence);
            }

            return WeeklySummaryDto.builder()
                    .greeting(textOrEmpty(node, "greeting"))
                    .observations(textOrEmpty(node, "observations"))
                    .suggestion(textOrEmpty(node, "suggestion"))
                    .dataConfidence(dataConfidence)       // always use our precomputed value
                    .isoYearWeek(isoYearWeek)
                    .generatedAt(LocalDateTime.now())
                    .cached(false)
                    .build();

        } catch (Exception e) {
            throw new com.cpcoach.exception.AnthropicApiException(
                    "Failed to parse weekly summary JSON from Claude. " +
                    "Raw response (first 300 chars): " +
                    json.substring(0, Math.min(json.length(), 300)), e);
        }
    }

    // -------------------------------------------------------------------------
    // Prompt section formatters
    // -------------------------------------------------------------------------

    private static String formatWeakTopics(List<TopicMastery> topics) {
        if (topics == null || topics.isEmpty()) {
            return "(No topics with sufficient data to score yet — encourage varied practice.)";
        }
        return topics.stream().map(tm -> {
            String scoreStr = tm.getScore() != null
                    ? String.format("%.2f", tm.getScore())
                    : "INSUFFICIENT_DATA";
            String bug = tm.getDominantBugCategory() != null
                    ? tm.getDominantBugCategory().name()
                    : "none recorded";
            return "  - %s: score %s, %d problems, dominant bug: %s"
                    .formatted(tm.getTag(), scoreStr, tm.getSampleSize(), bug);
        }).collect(Collectors.joining("\n"));
    }

    private static String formatRecurringBugs(List<RecurringBug> bugs) {
        if (bugs == null || bugs.isEmpty()) {
            return "(No submissions this week.)";
        }
        return bugs.stream().map(b ->
                "  - %s: %d time(s) (%.1f%% of submissions)"
                        .formatted(b.getBugCategory().name(), b.getCount(), b.getPercentage())
        ).collect(Collectors.joining("\n"));
    }

    private static String formatProblemsAttempted(List<AttemptedProblem> problems) {
        if (problems == null || problems.isEmpty()) {
            return "(No problems attempted this week.)";
        }
        return problems.stream().map(p -> {
            String rating = p.getRating() != null ? String.valueOf(p.getRating()) : "unrated";
            String tags   = (p.getTags() == null || p.getTags().isEmpty())
                    ? "no tags"
                    : String.join(", ", p.getTags());
            return "  - %s (%d%s, rated %s): [%s]"
                    .formatted(p.getName(), p.getContestId(), p.getProblemIndex(), rating, tags);
        }).collect(Collectors.joining("\n"));
    }

    private static String formatHintDistribution(Map<String, Long> dist) {
        if (dist == null || dist.isEmpty()) {
            return "(No hints requested this week.)";
        }
        // Display in level order
        StringBuilder sb = new StringBuilder();
        for (String level : new String[]{"NUDGE", "APPROACH", "NEAR_SOLUTION"}) {
            Long count = dist.get(level);
            if (count != null && count > 0) {
                sb.append("  - ").append(level).append(": ").append(count).append("\n");
            }
        }
        return sb.isEmpty() ? "(No hints requested this week.)" : sb.toString().stripTrailing();
    }

    private static String formatNotableSubmission(NotableSubmission sub) {
        if (sub == null) {
            return "(No submissions with subtlety assessment in this window.)";
        }
        String rootCause = sub.getRootCause() != null
                ? "\n  Root cause: " + sub.getRootCause()
                : "";
        return ("  Problem: %s (%d%s)\n" +
                "  Verdict: %s\n" +
                "  Bug category: %s\n" +
                "  Subtlety: %s%s")
                .formatted(
                        sub.getProblemName(), sub.getContestId(), sub.getProblemIndex(),
                        sub.getVerdict(),
                        sub.getBugCategory(),
                        sub.getSubtletyLevel(),
                        rootCause);
    }

    // -------------------------------------------------------------------------
    // Utilities
    // -------------------------------------------------------------------------

    /**
     * Strip markdown code fences if Claude added them.
     * Mirrors AnalysisPrompts.stripFences — same defensive pattern.
     */
    static String stripFences(String raw) {
        String trimmed = raw.strip();
        if (trimmed.startsWith("```")) {
            log.warn("WeeklySummaryPrompts: Claude wrapped JSON in markdown fences — stripping.");
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline < 0) return trimmed;
            trimmed = trimmed.substring(firstNewline + 1).strip();
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.lastIndexOf("```")).strip();
            }
        }
        return trimmed;
    }

    private static String textOrEmpty(JsonNode node, String field) {
        JsonNode n = node.get(field);
        return (n == null || n.isNull()) ? "" : n.asText().strip();
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode n = node.get(field);
        return (n == null || n.isNull()) ? null : n.asText().strip();
    }
}
