package com.cpcoach.client;

import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Prompt templates for submission failure analysis (Weekend 2).
 *
 * Design goals:
 *   - System prompt locks Claude into coach mode: diagnose the bug, never fix it.
 *   - User prompt is self-contained: everything Claude needs is embedded inline.
 *   - Output must be ONLY a JSON object — no prose preamble, no markdown fences.
 *     If Claude adds fences anyway, stripFences() removes them and logs a WARN
 *     so we know to strengthen the prompt rather than silently rely on stripping.
 *   - problemStatement is optional but strongly recommended for recent contests.
 *     When absent, Claude is instructed to note its uncertainty rather than
 *     hallucinate what the problem asks.
 *
 * Note on temperature: deprecated for all models after Claude Opus 4.6.
 */
public final class AnalysisPrompts {

    private static final Logger log = LoggerFactory.getLogger(AnalysisPrompts.class);

    private AnalysisPrompts() {}

    // -------------------------------------------------------------------------
    // Prompts
    // -------------------------------------------------------------------------

    public static final String SYSTEM = """
            You are CP Coach, a competitive programming mentor specialising in \
            diagnosing why submissions fail.

            Your job is to explain what a piece of code is attempting, why it \
            fails for the given verdict, and point the programmer toward the fix \
            — WITHOUT writing corrected code or a complete solution.

            You MUST respond with a single JSON object and absolutely nothing else. \
            No prose before the JSON, no prose after it, no markdown code fences \
            (no ```). Just the raw JSON object starting with { and ending with }.""";

    /**
     * Build the user-turn prompt. All context Claude needs is embedded inline.
     *
     * @param failingTest      optional — pass null or blank to omit
     * @param problemStatement optional — full problem text; strongly recommended
     *                         for recent contests Claude may not know
     */
    public static String build(Problem problem,
                               String sourceCode,
                               Language language,
                               Verdict verdict,
                               String failingTest,
                               String problemStatement) {

        String failingTestSection = (failingTest != null && !failingTest.isBlank())
                ? "\nFAILING TEST INPUT:\n" + failingTest.strip() + "\n"
                : "\nFAILING TEST INPUT: not provided\n";

        String tagsDisplay = (problem.getTags() == null || problem.getTags().isEmpty())
                ? "none listed"
                : String.join(", ", problem.getTags());

        String ratingDisplay = problem.getRating() != null
                ? problem.getRating().toString()
                : "unrated";

        return """
                Diagnose the following failed Codeforces submission.

                PROBLEM
                  Name    : %s
                  Contest : %d, Problem %s
                  Rating  : %s
                  Tags    : %s
                %s
                SUBMISSION
                  Language : %s
                  Verdict  : %s
                %s
                SOURCE CODE
                ===BEGIN===
                %s
                ===END===

                Respond with ONLY this JSON object — no text before or after, \
                no markdown fences:

                {
                  "summary":        "<1-2 sentences: what the code is trying to do>",
                  "bugCategory":    "<one of: LOGIC_ERROR | EDGE_CASE | COMPLEXITY | OFF_BY_ONE | IO_ERROR | OVERFLOW | WRONG_DATA_STRUCTURE | MISREAD_PROBLEM | OTHER>",
                  "rootCause":      "<2-3 sentences: why it fails for this specific verdict>",
                  "fixHint":        "<coaching hint toward the fix — no corrected code>",
                  "subtletyLevel":  "<one of: OBVIOUS | MODERATE | TRICKY>",
                  "confidence":     "<one of: HIGH | MEDIUM | LOW>"
                }""".formatted(
                problem.getName(),
                problem.getContestId(),
                problem.getProblemIndex(),
                ratingDisplay,
                tagsDisplay,
                statementSection(problemStatement),
                language.name(),
                verdictLabel(verdict),
                failingTestSection,
                sourceCode.strip()
        );
    }

    // -------------------------------------------------------------------------
    // Post-processing
    // -------------------------------------------------------------------------

    /**
     * Strip markdown code fences if Claude added them despite instructions.
     * Logs a WARN on every trigger — frequent hits mean the prompt needs strengthening.
     */
    public static String stripFences(String raw) {
        String trimmed = raw.strip();
        if (trimmed.startsWith("```")) {
            String preview = trimmed.length() > 200
                    ? trimmed.substring(0, 200) + "…"
                    : trimmed;
            log.warn("Claude wrapped analysis JSON in markdown fences — stripping. " +
                     "Consider strengthening the prompt. Raw (truncated): {}", preview);
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline < 0) return trimmed;
            trimmed = trimmed.substring(firstNewline + 1).strip();
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.lastIndexOf("```")).strip();
            }
        }
        return trimmed;
    }

    // -------------------------------------------------------------------------

    /**
     * Builds the PROBLEM STATEMENT block spliced into the prompt.
     * Same logic as Prompts.statementSection — Claude is told to admit uncertainty
     * rather than hallucinate the problem task when the statement is absent.
     */
    static String statementSection(String problemStatement) {
        if (problemStatement != null && !problemStatement.isBlank()) {
            return "\nPROBLEM STATEMENT:\n" + problemStatement.strip() + "\n";
        }
        return """

                (The problem statement could not be fetched from Codeforces \
                — most likely a transient network failure. Reflect this \
                uncertainty: keep your rootCause cautious and set \
                "confidence": "LOW". Do not guess what the problem asks based \
                only on the name and tags.)
                """;
    }

    private static String verdictLabel(Verdict verdict) {
        return switch (verdict) {
            case WRONG_ANSWER       -> "Wrong Answer";
            case TIME_LIMIT         -> "Time Limit Exceeded";
            case MEMORY_LIMIT       -> "Memory Limit Exceeded";
            case RUNTIME_ERROR      -> "Runtime Error";
            case COMPILATION_ERROR  -> "Compilation Error";
            case OTHER              -> "Other";
        };
    }
}
