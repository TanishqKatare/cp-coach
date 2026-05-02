package com.cpcoach.repository.projection;

/**
 * Native SQL projection — per-tag bug category frequency in the user's
 * submission history.
 *
 * One row per (tag, bugCategory) pair. A single submission on a problem with
 * N tags contributes N rows (one per tag), each with the same bug category.
 *
 * Used in MasteryScorer to compute:
 *   - dominantBugCategory: bug category with the highest count for this tag
 *   - bug_category_concentration: max(count) / total submissions on tag
 *
 * bugCategory is returned as String (native query returns the VARCHAR stored
 * value). MasteryScorer converts to BugCategory enum; unrecognised values
 * fall back to null rather than throwing.
 *
 * Column aliases:
 *   tag         → getTag()
 *   bugCategory → getBugCategory()
 *   count       → getCount()
 */
public interface TopicBugCategoryCount {
    String getTag();
    String getBugCategory();   // VARCHAR from DB; caller converts to enum
    long   getCount();
}
