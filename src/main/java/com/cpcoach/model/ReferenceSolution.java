package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A short accepted submission scraped from the Codeforces status page,
 * cached locally so we don't re-scrape on every analysis request.
 *
 * Multiple per (problem, language) — we typically keep 2–3, picked as the
 * shortest accepted entries to favour idiomatic over template-heavy code.
 *
 * Used only by SubmissionService to give Claude a concrete reference to
 * diff the failed submission against. Never shown to the user directly.
 */
@Entity
@Table(
    name = "reference_solutions",
    indexes = {
        @Index(name = "idx_refsol_problem_language",
               columnList = "problem_id, language")
    },
    uniqueConstraints = @UniqueConstraint(
        name = "uk_refsol_submission_id",
        columnNames = {"submission_id"}
    )
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReferenceSolution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Language language;

    /** Codeforces submission ID — unique across CF, used to dedup re-fetches. */
    @Column(name = "submission_id", nullable = false)
    private long submissionId;

    @Column(name = "source_code", nullable = false, columnDefinition = "TEXT")
    private String sourceCode;

    @Column(name = "fetched_at", nullable = false, updatable = false)
    private LocalDateTime fetchedAt;

    @PrePersist
    private void prePersist() {
        if (fetchedAt == null) {
            fetchedAt = LocalDateTime.now();
        }
    }
}
