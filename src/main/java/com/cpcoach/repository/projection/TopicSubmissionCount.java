package com.cpcoach.repository.projection;

/**
 * Native SQL interface projection — one row per problem tag in the user's
 * submission history.
 *
 * Column aliases in the native query must match getter names exactly (case-sensitive
 * after stripping "get" and lowercasing the first letter):
 *   tag              → getTag()
 *   count            → getCount()
 *   wrongAnswerCount → getWrongAnswerCount()
 *
 * tag: a single Codeforces problem tag (e.g. "dp", "graphs", "binary search").
 *      A problem with N tags contributes one row per tag (exploded via JOIN problem_tags).
 *
 * count: total UserSubmissionAccess rows for this user on problems with this tag,
 *        in the requested time window.
 *
 * wrongAnswerCount: subset of count where verdict = 'WRONG_ANSWER'.
 */
public interface TopicSubmissionCount {
    String getTag();
    long   getCount();
    long   getWrongAnswerCount();
}
