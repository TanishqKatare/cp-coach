package com.cpcoach.repository.projection;

/**
 * Native SQL projection — distinct problems the user has touched on each tag,
 * counting across BOTH hint and submission accesses (UNION, not UNION ALL).
 *
 * Used as the sampleSize denominator in the mastery scoring formula and for
 * the INSUFFICIENT_DATA threshold (< 3 problems → score = null).
 *
 * Column aliases:
 *   tag              → getTag()
 *   distinctProblems → getDistinctProblems()
 */
public interface TopicDistinctProblems {
    String getTag();
    long   getDistinctProblems();
}
