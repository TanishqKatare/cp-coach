package com.cpcoach.repository.projection;

/**
 * Native SQL interface projection — one row per problem tag in the user's hint history.
 *
 * Column aliases in the native query:
 *   tag      → getTag()
 *   count    → getCount()
 *   avgLevel → getAvgLevel()
 *
 * avgLevel: numeric average of hint level, where NUDGE=1, APPROACH=2, NEAR_SOLUTION=3.
 *   e.g. 2.4 means the user mostly requests APPROACH hints with some NEAR_SOLUTION.
 *   Computed in SQL via CASE WHEN on the stored string enum value.
 *   Returns null if no hint accesses exist for this tag (shouldn't happen in practice
 *   since rows only appear when count > 0, but defensive null-handling is warranted).
 */
public interface TopicHintCount {
    String  getTag();
    long    getCount();
    Double  getAvgLevel();   // Double (boxed) to allow null from SQL AVG on empty set
}
