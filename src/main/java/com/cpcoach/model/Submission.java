package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A failed Codeforces submission that has been analysed by Claude.
 *
 * Dedup key: (sourceHash, problem, verdict).
 *   - sourceHash is SHA-256 of normalised source (trimmed whitespace, LF endings).
 *   - verdict is part of the key because the same code can fail differently
 *     on different runs (WA → logic bug; TLE → complexity bug) and needs a
 *     distinct analysis for each failure mode.
 *
 * analysis stores the raw JSON returned by Claude; bugCategory is extracted
 * from that JSON and stored as a typed enum for future querying.
 */
@Entity
@Table(
    name = "submissions",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_submission_hash_problem_verdict",
        columnNames = {"source_hash", "problem_id", "verdict"}
    )
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @Column(name = "source_code", nullable = false, columnDefinition = "TEXT")
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Language language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Verdict verdict;

    /**
     * SHA-256 hex digest of the normalised source code.
     * Fixed length: 64 hex characters.
     */
    @Column(name = "source_hash", nullable = false, length = 64)
    private String sourceHash;

    /** Raw JSON string returned by Claude — see AnalysisPrompts for schema. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String analysis;

    @Enumerated(EnumType.STRING)
    @Column(name = "bug_category", nullable = false, length = 25)
    private BugCategory bugCategory;

    /**
     * How subtle the bug was, as assessed by Claude. Added in Weekend 4.
     * Nullable — pre-existing rows start NULL and are backfilled by
     * SubmissionBackfillService on the first startup after this column is added.
     * Use SubtletyLevel.MODERATE as a fallback in any code that sorts by this
     * and encounters a null (should be rare once backfill completes).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "subtlety_level", length = 10)
    private SubtletyLevel subtletyLevel;

    @Column(name = "analyzed_at", nullable = false, updatable = false)
    private LocalDateTime analyzedAt;

    @PrePersist
    private void prePersist() {
        if (analyzedAt == null) {
            analyzedAt = LocalDateTime.now();
        }
    }
}
