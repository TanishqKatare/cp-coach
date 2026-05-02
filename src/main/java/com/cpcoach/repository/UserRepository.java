package com.cpcoach.repository;

import com.cpcoach.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Primary lookup for login and uniqueness checks.
     * IgnoreCase is a safety net — usernames are always stored lowercase,
     * but this guards against any future inconsistency.
     */
    Optional<User> findByUsernameIgnoreCase(String username);

    /** Used by CF handle validation to guard uniqueness before persisting. */
    Optional<User> findByCodeforcesHandle(String handle);

    /** Fast existence check at registration — avoids loading the full entity. */
    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByCodeforcesHandle(String handle);

    /**
     * Count distinct problems the user has touched across BOTH hints and submissions.
     * A problem the user requested a hint for AND submitted a failed solution to is
     * counted once. Native query — JPQL doesn't support UNION in standard form.
     */
    @Query(value = """
            SELECT COUNT(DISTINCT problem_id) FROM (
                SELECT h.problem_id
                FROM hints h
                JOIN user_hint_accesses uha ON h.id = uha.hint_id
                WHERE uha.user_id = :userId
                UNION
                SELECT s.problem_id
                FROM submissions s
                JOIN user_submission_accesses usa ON s.id = usa.submission_id
                WHERE usa.user_id = :userId
            ) AS combined
            """, nativeQuery = true)
    long countDistinctProblemsAttemptedByUserId(@Param("userId") Long userId);

    /**
     * Most recent activity timestamp across BOTH junction tables.
     * Used to populate InsightsDto.lastActiveAt.
     *
     * UNION ALL (not UNION) — dedup is unnecessary when taking a MAX,
     * so UNION ALL avoids the sort/hash step PostgreSQL uses for UNION DISTINCT.
     *
     * Returns null when the user has no activity at all (new account).
     */
    @Query(value = """
            SELECT MAX(accessed_at) FROM (
                SELECT accessed_at FROM user_hint_accesses       WHERE user_id = :userId
                UNION ALL
                SELECT accessed_at FROM user_submission_accesses WHERE user_id = :userId
            ) t
            """, nativeQuery = true)
    LocalDateTime findLastActiveAtByUserId(@Param("userId") Long userId);
}
