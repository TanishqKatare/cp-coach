package com.cpcoach.client;

import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;

/**
 * Prompt templates for the three hint levels.
 *
 * Design rules encoded in each template:
 *   NUDGE        — asks ONE guiding question, no algorithm names, tags hidden
 *   APPROACH     — names the algorithm, explains why, no code at all
 *   NEAR_SOLUTION — pseudocode walkthrough, explicit steps, no compilable code
 *
 * problemStatement is optional.  When present it is embedded verbatim so Claude
 * has the exact task constraints.  When absent, Claude is explicitly instructed
 * to admit if it cannot give specific guidance — preventing the "generic advice
 * for a problem I don't know" failure mode seen with recent CF rounds.
 */
public final class Prompts {

    private Prompts() {}

    public static final String SYSTEM = """
            You are CP Coach, a competitive programming mentor. \
            Your role is to guide programmers toward solutions without giving them away. \
            Be concise (under 200 words), encouraging, and pedagogical. \
            Never show complete, compilable code in any language.""";

    /**
     * Build the user-turn prompt for the given problem, level, and optional statement.
     *
     * @param problemStatement full problem text — null or blank means "not provided"
     */
    public static String build(Problem problem, HintLevel level, String problemStatement) {
        return switch (level) {
            case NUDGE        -> nudge(problem, problemStatement);
            case APPROACH     -> approach(problem, problemStatement);
            case NEAR_SOLUTION -> nearSolution(problem, problemStatement);
        };
    }

    // -------------------------------------------------------------------------

    private static String nudge(Problem p, String stmt) {
        return """
                A competitive programmer is stuck on this Codeforces problem:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s
                %s
                Give them a single, thought-provoking guiding question that points toward \
                the key insight. Do NOT name any algorithm or data structure. \
                Do NOT reveal the approach. \
                The goal is to trigger their thinking, not lead them to the answer."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated",
                        statementSection(stmt)
                );
    }

    private static String approach(Problem p, String stmt) {
        return """
                A competitive programmer has been stuck on this Codeforces problem for a while:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s
                Tags    : %s
                %s
                Name the primary algorithm or data structure required and explain in 2–3 sentences \
                why it fits this problem. Do not write any code or pseudocode."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated",
                        p.getTags().isEmpty() ? "none listed" : String.join(", ", p.getTags()),
                        statementSection(stmt)
                );
    }

    private static String nearSolution(Problem p, String stmt) {
        return """
                A competitive programmer needs detailed guidance on this Codeforces problem:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s
                Tags    : %s
                %s
                Provide a pseudocode-level walkthrough: key data structures, the main steps \
                of the algorithm, and the expected time/space complexity. \
                Be specific enough that an experienced programmer could implement it, \
                but do NOT write compilable Java, C++, or Python code."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated",
                        p.getTags().isEmpty() ? "none listed" : String.join(", ", p.getTags()),
                        statementSection(stmt)
                );
    }

    /**
     * Builds the PROBLEM STATEMENT block that is spliced into every template.
     *
     * When the statement is present: embed it verbatim so Claude has the exact task.
     * When absent: explicitly instruct Claude to admit it cannot give specific guidance
     *              rather than falling back to generic advice that may be wrong.
     */
    static String statementSection(String problemStatement) {
        if (problemStatement != null && !problemStatement.isBlank()) {
            return "\nPROBLEM STATEMENT:\n" + problemStatement.strip() + "\n";
        }
        return """

                (Problem statement not provided. If this problem is in your training data, \
                use what you know. If it is not — for example it is from a recent contest — \
                say so clearly and ask the user to paste the problem statement \
                rather than giving generic advice that may be wrong for this specific problem.)
                """;
    }
}
