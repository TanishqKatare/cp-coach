package com.cpcoach.repository;

import com.cpcoach.model.UserHintAccess;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserHintAccessRepository extends JpaRepository<UserHintAccess, Long> {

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
}
