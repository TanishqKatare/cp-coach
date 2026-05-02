package com.cpcoach.repository;

import com.cpcoach.model.UserHintAccess;
import com.cpcoach.repository.projection.HintLevelCount;
import com.cpcoach.repository.projection.TopicHintCount;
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

@Repository
public interface UserHintAccessRepository extends JpaRepository<UserHintAccess, Long> {

    // -------------------------------------------------------------------------
    // Existing — history pagination (Weekend 3)
    // -------------------------------------------------------------------------

    /**
     * Paginated history with hint and problem eagerly fetched in one query.
     * Without @EntityGraph this is N+1: one query for accesses, one for each
     * access's hint, one for each hint's problem.
     */
    @EntityGraph(attributePaths = {"hint", "hint.problem"})
    Page<UserHintAccess> findByUserId(Long userId, Pageable pageable);

    @Query("SELECT COUNT(DISTINCT uha.hint.problem.id) FROM UserHintAccess uha WHERE uha.user.id = :userId")
    long countDistinctProblemsByUserId(@Param("userId") Long userId);

    long countByUserId(Long userId);

    /**
     * Access guard for GET /api/v1/hints/{id}.
     * Returns true only if the authenticated user has a history row for this hint,
     * preventing ID enumeration by users who never accessed the hint.
     */
    boolean existsByUserIdAndHintId(Long userId, Long hintId);

    // -------------------------------------------------------------------------
    // Weekend 4 — aggregation queries for weakness tracking
    // -------------------------------------------------------------------------

    /**
     * Frequency of each HintLevel in the user's hint history.
     * JPQL — level is a typed enum stored directly on the Hint entity.
     *
     * Returns at most 3 rows (one per HintLevel), sorted by count DESC.
     */
    @Query("""
            SELECT uha.hint.level AS level,
                   COUNT(uha)     AS count
            FROM UserHintAccess uha
            WHERE uha.user.id = :userId
              AND uha.accessedAt > :cutoff
            GROUP BY uha.hint.level
            ORDER BY count DESC
            """)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<HintLevelCount> hintLevelDistribution(@Param("userId") Long userId,
                                               @Param("cutoff") LocalDateTime cutoff);

    /**
     * Per-topic hint counts and average level, exploding problem_tags.
     * Native SQL — same reason as topicSubmissionCounts: JPQL cannot GROUP BY
     * across an @ElementCollection join portably.
     *
     * avgLevel maps the STRING enum column to a numeric value via CASE WHEN:
     *   NUDGE=1, APPROACH=2, NEAR_SOLUTION=3.
     * The result is the average hint level for this user on this topic.
     * A value of 2.8 means they mostly hit NEAR_SOLUTION (3) — strong hint usage,
     * indicating weakness on that topic.
     */
    @Query(value = """
            SELECT pt.tag     AS tag,
                   COUNT(uha.id) AS count,
                   AVG(CASE WHEN h.level = 'NUDGE'         THEN 1.0
                            WHEN h.level = 'APPROACH'      THEN 2.0
                            ELSE                                3.0
                       END)  AS avgLevel
            FROM   user_hint_accesses uha
            JOIN   hints       h   ON h.id  = uha.hint_id
            JOIN   problems    p   ON p.id  = h.problem_id
            JOIN   problem_tags pt ON pt.problem_id = p.id
            WHERE  uha.user_id = :userId
              AND  uha.accessed_at > :cutoff
            GROUP  BY pt.tag
            ORDER  BY count DESC
            """, nativeQuery = true)
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    List<TopicHintCount> topicHintCounts(@Param("userId") Long userId,
                                         @Param("cutoff") LocalDateTime cutoff);
}
