package com.cpcoach.client;

import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;

/**
 * Prompt templates for the three hint levels.
 *
 * Design rules encoded in each template:
 *   NUDGE         — ONE guiding question, no algorithm names, tags hidden
 *   APPROACH      — names the algorithm, explains why, no code at all
 *   NEAR_SOLUTION — committed, structured pseudocode walkthrough
 *
 * The problem statement is fetched automatically by ProblemService from the
 * public Codeforces problem page and embedded verbatim. The "absent" path is
 * only hit when the scrape fails (network blip, contest in progress, etc.) —
 * in that case Claude is told to recommend a retry rather than guess.
 */
public final class Prompts {

    private Prompts() {}

    public static final String SYSTEM = """
            You are CP Coach, a competitive programming mentor. \
            Your job is to guide programmers toward solutions without giving \
            them away. Be concise, encouraging, and pedagogical. Never write \
            complete, compilable code in any language.

            When you reason about the problem, do so silently. Your final \
            response must be polished and committed — never think out loud, \
            never write "Wait — actually…" or revise mid-response. If you \
            need to reconsider, do it before you start writing.""";

    /**
     * Build the user-turn prompt for the given problem and level.
     *
     * @param problemStatement full problem text — null or blank means scrape failed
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
                Your task: ask ONE thought-provoking guiding question that points \
                toward the key insight. Maximum two sentences total. \
                Do NOT name any algorithm or data structure. \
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
                Your task: name the primary algorithm or data structure required \
                and explain in 2–3 sentences why it fits this specific problem. \
                Reference the actual structure of the input/constraints. \
                Do NOT write any code or pseudocode. Maximum 100 words."""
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
                You have the full problem statement above. Reason it through \
                silently, decide on ONE approach, then write a confident, \
                committed walkthrough using exactly this structure (use these \
                Markdown headings verbatim):

                ## Approach
                One sentence naming the algorithm/technique.

                ## Why it works
                2–3 sentences. Refer to the actual constraints and structure \
                of THIS problem — no generic statements.

                ## Algorithm
                Numbered steps in clear pseudocode. Use plain English with \
                small inline expressions like `gcd(a[i], a[i+1])` or \
                `dp[i] = dp[i-1] + 1`. Do NOT write compilable Java/C++/Python. \
                Aim for 5–10 steps.

                ## Complexity
                Time and space, with a one-line justification each.

                Hard rules:
                  • Do not hedge ("maybe", "I think", "actually wait"). Commit.
                  • Do not show two competing approaches. Pick one.
                  • Do not include sample inputs/outputs.
                  • Total response under 350 words."""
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
     * Splice the problem statement into the prompt.
     *
     * Present (the normal path) — embed verbatim.
     * Absent (scrape failed) — instruct Claude to admit it cannot see the
     * problem and recommend a retry, rather than guess from name + tags.
     */
    static String statementSection(String problemStatement) {
        if (problemStatement != null && !problemStatement.isBlank()) {
            return "\nPROBLEM STATEMENT:\n" + problemStatement.strip() + "\n";
        }
        return """

                (The problem statement could not be fetched from Codeforces \
                — most likely a transient network failure or the contest has \
                not yet ended. Do not guess from the problem name and tags. \
                Reply briefly that you cannot see the problem text right now \
                and ask the user to retry shortly.)
                """;
    }
}
