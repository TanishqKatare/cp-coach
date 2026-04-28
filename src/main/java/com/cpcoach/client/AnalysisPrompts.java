package com.cpcoach.client;

import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Prompt templates for submission failure analysis.
 *
 * Design goals:
 *   - System prompt locks Claude into coach mode: diagnose the bug, never fix it.
 *   - User prompt is self-contained: problem statement + editorial + accepted
 *     reference solutions (all scraped automatically) are embedded so Claude
 *     has ground-truth context for the diagnosis.
 *   - Output must be ONLY a JSON object — no prose preamble, no markdown fences.
 *     If Claude adds fences anyway, stripFences() removes them and logs a WARN.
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

            You have access to the full problem statement, the contest editorial, \
            and accepted reference solutions in the same language. Use these as \
            ground truth: compare the user's code structurally against the \
            reference solutions to pinpoint the exact divergence that causes \
            the failure. Do not speculate when the evidence is in front of you.

            You MUST respond with a single JSON object and absolutely nothing else. \
            No prose before the JSON, no prose after it, no markdown code fences \
            (no ```). Just the raw JSON object starting with { and ending with }.""";

    /**
     * Build the user-turn prompt.
     *
     * @param failingTest       optional — null or blank to omit
     * @param problemStatement  auto-fetched from CF; null if scrape failed
     * @param editorial         auto-fetched from CF editorial blog; null if unavailable
     * @param referenceSources  accepted submissions in the same language; may be empty
     */
    public static String build(Problem problem,
                               String sourceCode,
                               Language language,
                               Verdict verdict,
                               String failingTest,
                               String problemStatement,
                               String editorial,
                               List<String> referenceSources) {

        String tagsDisplay = (problem.getTags() == null || problem.getTags().isEmpty())
                ? "none listed"
                : String.join(", ", problem.getTags());

        String ratingDisplay = problem.getRating() != null
                ? problem.getRating().toString()
                : "unrated";

        String failingTestSection = (failingTest != null && !failingTest.isBlank())
                ? "\nFAILING TEST INPUT:\n" + failingTest.strip() + "\n"
                : "\nFAILING TEST INPUT: not provided\n";

        return """
                Diagnose the following failed Codeforces submission.

                PROBLEM
                  Name    : %s
                  Contest : %d, Problem %s
                  Rating  : %s
                  Tags    : %s
                %s
                %s
                SUBMISSION
                  Language : %s
                  Verdict  : %s
                %s
                USER'S SOURCE CODE
                ===BEGIN===
                %s
                ===END===
                %s
                Respond with ONLY this JSON object — no text before or after, \
                no markdown fences:

                {
                  "summary":        "<1-2 sentences: what the code is trying to do>",
                  "bugCategory":    "<one of: LOGIC_ERROR | EDGE_CASE | COMPLEXITY | OFF_BY_ONE | IO_ERROR | OVERFLOW | WRONG_DATA_STRUCTURE | MISREAD_PROBLEM | OTHER>",
                  "rootCause":      "<2-3 sentences: cite the specific line or pattern in the user's code that diverges from the correct approach>",
                  "fixHint":        "<coaching hint pointing to the fix — reference the editorial approach or reference solution structure if helpful, but do not paste corrected code>",
                  "subtletyLevel":  "<one of: OBVIOUS | MODERATE | TRICKY>",
                  "confidence":     "<one of: HIGH | MEDIUM | LOW>"
                }""".formatted(
                problem.getName(),
                problem.getContestId(),
                problem.getProblemIndex(),
                ratingDisplay,
                tagsDisplay,
                statementSection(problemStatement),
                editorialSection(editorial),
                language.name(),
                verdictLabel(verdict),
                failingTestSection,
                sourceCode.strip(),
                referenceSolutionsSection(referenceSources, language)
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
    // Prompt sections
    // -------------------------------------------------------------------------

    static String statementSection(String problemStatement) {
        if (problemStatement != null && !problemStatement.isBlank()) {
            return "\nPROBLEM STATEMENT:\n" + problemStatement.strip() + "\n";
        }
        return """

                (The problem statement could not be fetched from Codeforces \
                — most likely a transient network failure. Reflect this \
                uncertainty: keep your rootCause cautious and set \
                "confidence": "LOW".)
                """;
    }

    static String editorialSection(String editorial) {
        if (editorial != null && !editorial.isBlank()) {
            return "\nEDITORIAL (full contest tutorial — find the section for this problem):\n"
                    + editorial.strip() + "\n";
        }
        return "\n(Editorial not available for this problem.)\n";
    }

    static String referenceSolutionsSection(List<String> sources, Language language) {
        if (sources == null || sources.isEmpty()) {
            return "\n(No accepted reference solutions available in " + language.name() + ".)\n";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("\nACCEPTED REFERENCE SOLUTIONS IN ").append(language.name())
          .append(" (these are correct — use them as ground truth for your diff):\n");
        for (int i = 0; i < sources.size(); i++) {
            sb.append("\n--- Reference ").append(i + 1).append(" ---\n")
              .append("===BEGIN===\n")
              .append(sources.get(i).strip()).append("\n")
              .append("===END===\n");
        }
        return sb.toString();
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
