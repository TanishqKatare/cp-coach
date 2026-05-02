package com.cpcoach.dto;

/**
 * Direction of a bug category's frequency relative to the 30-day baseline.
 *
 * Computed by comparing the 7-day count to the expected 7-day rate if bugs
 * were uniformly distributed over the last 30 days (count30d / 4):
 *   UP    → count7d * 4 > count30d  (bug appearing more than average recently)
 *   DOWN  → count7d * 4 < count30d  (bug appearing less than average recently)
 *   STABLE → equal, or no 30-day data at all
 */
public enum BugTrend {
    UP,
    DOWN,
    STABLE
}
