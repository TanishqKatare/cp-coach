package com.cpcoach.model;

/**
 * How subtle / tricky the bug in a failed submission was, as assessed by Claude.
 *
 * Ordinal encodes severity (OBVIOUS < MODERATE < TRICKY), so natural ordering
 * is correct — sorting DESC by ordinal gives the "most notable" submission first.
 *
 * Stored as STRING in the submissions.subtlety_level column (Weekend 4 addition).
 * Pre-existing rows have NULL and are backfilled on first startup via
 * SubmissionBackfillService.
 */
public enum SubtletyLevel {
    OBVIOUS,
    MODERATE,
    TRICKY
}
