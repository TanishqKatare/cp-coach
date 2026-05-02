package com.cpcoach.repository;

import com.cpcoach.model.UserSubmissionAccess;
import com.cpcoach.repository.projection.BugCategoryCount;
import com.cpcoach.repository.projection.TopicBugCategoryCount;
import com.cpcoach.repository.projection.TopicDistinctProblems;
import com.cpcoach.repository.projection.TopicSubmissionCount;
import com.cpcoach.repository.projection.VerdictCount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.QueryHint;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserSubmissionAccessRepository extends JpaRepository<UserSubmissionAccess, Long> {

    // -------------------------------------------------------------------------
    // Existing — history pagination (Weekend 3)
    // -------------------------------------------------------------------------

    @EntityGraph(attributePaths = {"submission", "submission.problem"})
    Page<UserSubmissionAccess> findByUserId(Long userId, Pageable pageable);

    @Query("SELECT COUNT(DISTINCT usa.submission.problem.id) FROM UserSubmissionAccess usa WHERE usa.user.id = :userId")
    long countDistinctProblemsByUserId(@Param("userId") Long userId);

    long countByUserId(Long userId);

    /**
     * Access guard for GET /api/v1/submissions/{id}.
     * Returns true only if the authenticated user has a history row for this submission,
     * preventing ID enumeration by users who never triggered the analysis.
     */
    boolean existsByUserIdAndSubmissionId(Long userId, Long submissionId);

    // -------------------------------------------------------------------------
    // Weekend 4 — aggregation queries for weakness tracking
    //
    // sinceDays is nullable. The service computes:
    //   LocalDateTime cutoff = sinceDays == null ? null : LocalDateTime.now().minusDays(sinceDays);
    // and passes it here. The (:cutoff IS NULL OR ...) guard makes all queries
    // all-time when cutoff is null, without a separate query variant.
    // -------------------------------------------------------------------------

    /**
     * Frequency of each BugCategory in the user's submission history.
     * JPQL — no element-collection explosion needed; bugCategory is a typed column.
     *
     * Returns at most 9 rows (one per BugCategory value), sorted by count DESC.
     */
    @Query("""
            SELECT usa.submission.bugCategory AS category,
                   COUNT(usa) AS count
            FROM UserSubmissionAccess usa
            WHERE usa.user.id = :userId
              AND usa.accessedAt > :cutoff
            GROUP BY usa.submission.bugCategory
            ORDER BY count DESC
            """)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<BugCategoryCount> bugCategoryFrequency(@Param("userId")  Long userId,
                                                @Param("cutoff")  LocalDateTime cutoff);

    /**
     * Per-topic submission counts, exploding problem_tags so each tag is its own row.
     * Native SQL — JPQL cannot JOIN an @ElementCollection table in a GROUP BY
     * aggregation portably.
     *
     * wrongAnswerCount: subset of total count where verdict = 'WRONG_ANSWER',
     * used in the wa_rate component of the mastery scoring formula.
     *
     * A single problem contributes one row per tag (e.g. a DP+graphs problem
     * increments both "dp" and "graphs"). This is intentional: the user's
     * interaction with that problem is evidence for both topics.
     */
    @Query(value = """
            SELECT pt.tag                                                  AS tag,
                   COUNT(usa.id)                                           AS count,
                   COUNT(CASE WHEN s.verdict = 'WRONG_ANSWER' THEN 1 END) AS wrongAnswerCount
            FROM   user_submission_accesses usa
            JOIN   submissions  s   ON s.id  = usa.submission_id
            JOIN   problems     p   ON p.id  = s.problem_id
            JOIN   problem_tags pt  ON pt.problem_id = p.id
            WHERE  usa.user_id = :userId
              AND  usa.accessed_at > :cutoff
            GROUP  BY pt.tag
            ORDER  BY count DESC
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<TopicSubmissionCount> topicSubmissionCounts(@Param("userId") Long userId,
                                                     @Param("cutoff") LocalDateTime cutoff);

    /**
     * Distinct problems the user has touched on each tag, spanning BOTH
     * hint and submission accesses (UNION deduplicates across tables).
     *
     * This is the authoritative sampleSize for a tag: a problem counts once
     * regardless of whether the user got hints, submitted code, or both.
     *
     * UNION (not UNION ALL) is intentional — we want to deduplicate the same
     * problem_id appearing in both tables before counting.
     *
     * Note: although this query reads user_hint_accesses, it lives here because
     * it is conceptually a cross-cutting insight query and UserSubmissionAccess
     * is the natural home for submission-centric topic aggregations.
     */
    @Query(value = """
            SELECT pt.tag                              AS tag,
                   COUNT(DISTINCT touched.problem_id)  AS distinctProblems
            FROM (
                SELECT s.problem_id
                FROM   user_submission_accesses usa
                JOIN   submissions s ON s.id = usa.submission_id
                WHERE  usa.user_id = :userId
                  AND  usa.accessed_at > :cutoff
                UNION
                SELECT h.problem_id
                FROM   user_hint_accesses uha
                JOIN   hints h ON h.id = uha.hint_id
                WHERE  uha.user_id = :userId
                  AND  uha.accessed_at > :cutoff
            ) AS touched
            JOIN problem_tags pt ON pt.problem_id = touched.problem_id
            GROUP BY pt.tag
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<TopicDistinctProblems> distinctProblemCountByTag(@Param("userId") Long userId,
                                                          @Param("cutoff") LocalDateTime cutoff);

    /**
     * Per-tag, per-bugCategory submission count for the user.
     * One row per (tag, bugCategory) pair.
     *
     * Used in MasteryScorer to compute:
     *   - dominantBugCategory: most frequent category on this tag
     *   - bug_category_concentration: max(count) / total_submissions_on_tag
     *
     * The query does NOT order within tag — MasteryScorer finds the max in Java
     * to avoid depending on SQL ordering surviving groupingBy().
     */
    @Query(value = """
            SELECT pt.tag            AS tag,
                   s.bug_category    AS bugCategory,
                   COUNT(usa.id)     AS count
            FROM   user_submission_accesses usa
            JOIN   submissions  s   ON s.id  = usa.submission_id
            JOIN   problems     p   ON p.id  = s.problem_id
            JOIN   problem_tags pt  ON pt.problem_id = p.id
            WHERE  usa.user_id = :userId
              AND  usa.accessed_at > :cutoff
            GROUP  BY pt.tag, s.bug_category
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<TopicBugCategoryCount> bugCategoryByTag(@Param("userId") Long userId,
                                                  @Param("cutoff") LocalDateTime cutoff);

    /**
     * Distinct problem IDs the user touched (hints OR submissions) in the window.
     * Used by WeeklySummaryService to load problems-with-tags for the Claude context.
     * UNION ALL here is fine — we SELECT DISTINCT in the outer query.
     */
    @Query(value = """
            SELECT DISTINCT touched.problem_id
            FROM (
                SELECT s.problem_id
                FROM   user_submission_accesses usa
                JOIN   submissions s ON s.id = usa.submission_id
                WHERE  usa.user_id = :userId
                  AND  usa.accessed_at > :cutoff
                UNION ALL
                SELECT h.problem_id
                FROM   user_hint_accesses uha
                JOIN   hints h ON h.id = uha.hint_id
                WHERE  uha.user_id = :userId
                  AND  uha.accessed_at > :cutoff
            ) AS touched
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<Long> findDistinctProblemIdsInWindow(@Param("userId")  Long userId,
                                              @Param("cutoff")  LocalDateTime cutoff);

    /**
     * The submission (by ID) with the highest SubtletyLevel the user accessed
     * in the window — used as "mostNotableSubmission" in the weekly summary context.
     *
     * Ordering: TRICKY (3) > MODERATE (2) > OBVIOUS (1) via CASE WHEN on the
     * stored VARCHAR. Falls back to most-recent accessed_at on tie.
     * Rows with subtlety_level IS NULL are excluded (unfilled pre-Weekend-4 rows
     * that the backfill service hasn't processed yet, or future NULL-prevention).
     *
     * Returns Optional.empty() when the user has no qualifying submissions in window.
     */
    @Query(value = """
            SELECT usa.submission_id
            FROM   user_submission_accesses usa
            JOIN   submissions s ON s.id = usa.submission_id
            WHERE  usa.user_id = :userId
              AND  usa.accessed_at > :cutoff
              AND  s.subtlety_level IS NOT NULL
            ORDER BY
                CASE s.subtlety_level
                    WHEN 'TRICKY'   THEN 3
                    WHEN 'MODERATE' THEN 2
                    WHEN 'OBVIOUS'  THEN 1
                    ELSE 0
                END DESC,
                usa.accessed_at DESC
            LIMIT 1
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    Optional<Long> findMostNotableSubmissionId(@Param("userId") Long userId,
                                               @Param("cutoff") LocalDateTime cutoff);

    /**
     * Frequency of each Verdict in the user's submission history.
     * JPQL — verdict is a typed enum column, no tag explosion needed.
     */
    @Query("""
            SELECT usa.submission.verdict AS verdict,
                   COUNT(usa)             AS count
            FROM UserSubmissionAccess usa
            WHERE usa.user.id = :userId
              AND usa.accessedAt > :cutoff
            GROUP BY usa.submission.verdict
            ORDER BY count DESC
            """)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<VerdictCount> recentVerdictDistribution(@Param("userId") Long userId,
                                                 @Param("cutoff") LocalDateTime cutoff);
}
