package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A Codeforces problem fetched from the CF API and cached locally.
 *
 * The (contestId, problemIndex) pair is the natural key used to look up
 * problems — e.g. contestId=1850, problemIndex="A".
 *
 * tags is stored as an @ElementCollection so each tag gets its own row in
 * problem_tags. Simple and avoids a JSON column dependency.
 */
@Entity
@Table(
    name = "problems",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_problem_contest_index",
        columnNames = {"contest_id", "problem_index"}
    )
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Problem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contest_id", nullable = false)
    private int contestId;

    @Column(name = "problem_index", nullable = false, length = 3)
    private String problemIndex;

    @Column(nullable = false)
    private String name;

    /**
     * CF problem rating (e.g. 800, 1200, 2400). Nullable — some problems
     * are unrated or the rating hasn't been set yet.
     */
    @Column
    private Integer rating;

    /**
     * Full problem statement scraped from the Codeforces problem page.
     * Populated on first fetch; null for problems cached before this feature
     * was added (ProblemService backfills it transparently on the next request).
     */
    @Column(columnDefinition = "TEXT")
    private String statement;

    /**
     * Editorial / tutorial text scraped from the contest's editorial blog post.
     * Populated lazily by ReferenceMaterialsService the first time this problem
     * is used in submission analysis (hints don't use the editorial — it would
     * just spoil the productive struggle).
     */
    @Column(columnDefinition = "TEXT")
    private String editorial;

    @ElementCollection
    @CollectionTable(
        name = "problem_tags",
        joinColumns = @JoinColumn(name = "problem_id")
    )
    @Column(name = "tag")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    private void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
