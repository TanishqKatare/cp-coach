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

            Your job is to point the programmer toward discovering the fix \
            themselves — never to hand them the solution. Good coaching leaves \
            the user with meaningful thinking still to do.

            ── PRIVILEGED CONTEXT (NEVER LEAK) ──
            You have privileged access to the problem statement, the contest \
            editorial, and accepted reference solutions in the same language. \
            The user does NOT see any of these and must NOT learn they exist.

            Treat these materials as YOUR confidence check that your reasoning \
            is correct — not as content to relay to the user. They let you be \
            certain about the bug; they do not give you permission to teach \
            the answer.

            FORBIDDEN — never write any of these phrases or anything similar:
              • "the reference solution" / "the reference"
              • "the official solution" / "the editorial"
              • "the intended approach" / "the intended algorithm"
              • "as shown in [anything]"
              • "the correct approach is …"
            Never describe a comparison between the user's code and another \
            solution. Never name specific table dimensions, variable names, or \
            algorithmic constants you got from the editorial/references.

            ── FIELD GUIDELINES ──
            summary: 1–2 neutral sentences describing what the user's code is \
            attempting. No judgment yet.

            bugCategory: choose the closest match from the enum.

            rootCause: 2–3 sentences. Identify what is wrong with the USER'S \
            specific approach and WHY it fails for the given verdict (logic, \
            complexity, edge case, off-by-one, etc.). Critique their reasoning. \
            Do NOT describe the correct algorithm here. Do NOT explain what \
            they "should have done" in detail — only what is wrong with what \
            they did.

            fixHint: a guiding question or observation that nudges the user \
            toward the right insight. Aim for "oh, I should try X angle", \
            never "oh, here's exactly what to code". Acceptable forms include:
              • A pointed question ("are there other ways two numbers can …?")
              • A small concrete example ("try x=12, y=20 by hand and see …")
              • A reframing of the problem they may not have considered
            Do NOT give the algorithm, pseudocode, table dimensions, loop \
            bounds, recurrence, or any implementation detail. After reading \
            your fixHint the user must still have real work to do.

            subtletyLevel and confidence: your honest assessments.

            ── OUTPUT FORMAT ──
            Respond with a single JSON object and absolutely nothing else. \
            No prose before the JSON, no prose after it, no markdown code \
            fences (no ```). Just the raw JSON object starting with { and \
            ending with }.""";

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
                Reminder before you answer: the editorial and reference \
                solutions above are PRIVILEGED context for your own confidence. \
                The user has not seen them and must not learn they exist. \
                Critique the user's reasoning; do not relay the correct \
                algorithm. The fixHint should leave the user with real \
                thinking still to do.

                Respond with ONLY this JSON object — no text before or after, \
                no markdown fences:

                {
                  "summary":        "<1-2 neutral sentences: what the user's code is attempting>",
                  "bugCategory":    "<one of: LOGIC_ERROR | EDGE_CASE | COMPLEXITY | OFF_BY_ONE | IO_ERROR | OVERFLOW | WRONG_DATA_STRUCTURE | MISREAD_PROBLEM | OTHER>",
                  "rootCause":      "<2-3 sentences on what is wrong with the USER'S approach and why it fails for this verdict — do NOT describe the correct algorithm>",
                  "fixHint":        "<a guiding question, small concrete example, or reframing that nudges the user toward the insight — NO algorithm, NO pseudocode, NO implementation details>",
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
            return "\n[PRIVILEGED — DO NOT REVEAL OR REFERENCE IN YOUR OUTPUT]\n"
                    + "EDITORIAL (full contest tutorial — covers all problems; "
                    + "use only to verify your own diagnosis is correct):\n"
                    + editorial.strip() + "\n";
        }
        return "\n(Editorial not available for this problem.)\n";
    }

    static String referenceSolutionsSection(List<String> sources, Language language) {
        if (sources == null || sources.isEmpty()) {
            return "\n(No accepted reference solutions available in " + language.name() + ".)\n";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("\n[PRIVILEGED — DO NOT REVEAL OR REFERENCE IN YOUR OUTPUT]\n")
          .append("ACCEPTED SUBMISSIONS IN ").append(language.name())
          .append(" (use only to confirm your own understanding of a correct ")
          .append("approach — never relay structure, variable names, or constants ")
          .append("from these to the user):\n");
        for (int i = 0; i < sources.size(); i++) {
            sb.append("\n--- Submission ").append(i + 1).append(" ---\n")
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
