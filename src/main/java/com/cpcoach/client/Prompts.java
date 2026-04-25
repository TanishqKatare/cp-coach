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
 */
public final class Prompts {

    private Prompts() {}

    public static final String SYSTEM = """
            You are CP Coach, a competitive programming mentor. \
            Your role is to guide programmers toward solutions without giving them away. \
            Be concise (under 200 words), encouraging, and pedagogical. \
            Never show complete, compilable code in any language.""";

    /**
     * Build the user-turn prompt for the given problem and hint level.
     */
    public static String build(Problem problem, HintLevel level) {
        return switch (level) {
            case NUDGE -> nudge(problem);
            case APPROACH -> approach(problem);
            case NEAR_SOLUTION -> nearSolution(problem);
        };
    }

    // -------------------------------------------------------------------------

    private static String nudge(Problem p) {
        return """
                A competitive programmer is stuck on this Codeforces problem:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s

                Give them a single, thought-provoking guiding question that points toward \
                the key insight. Do NOT name any algorithm or data structure. \
                Do NOT reveal the approach. \
                The goal is to trigger their thinking, not lead them to the answer."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated"
                );
    }

    private static String approach(Problem p) {
        return """
                A competitive programmer has been stuck on this Codeforces problem for a while:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s
                Tags    : %s

                Name the primary algorithm or data structure required and explain in 2–3 sentences \
                why it fits this problem. Do not write any code or pseudocode."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated",
                        p.getTags().isEmpty() ? "none listed" : String.join(", ", p.getTags())
                );
    }

    private static String nearSolution(Problem p) {
        return """
                A competitive programmer needs detailed guidance on this Codeforces problem:

                Problem : %s  (Contest %d, Problem %s)
                Rating  : %s
                Tags    : %s

                Provide a pseudocode-level walkthrough: key data structures, the main steps \
                of the algorithm, and the expected time/space complexity. \
                Be specific enough that an experienced programmer could implement it, \
                but do NOT write compilable Java, C++, or Python code."""
                .formatted(
                        p.getName(),
                        p.getContestId(),
                        p.getProblemIndex(),
                        p.getRating() != null ? p.getRating().toString() : "unrated",
                        p.getTags().isEmpty() ? "none listed" : String.join(", ", p.getTags())
                );
    }
}
