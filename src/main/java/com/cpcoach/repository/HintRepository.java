package com.cpcoach.repository;

import com.cpcoach.model.Hint;
import com.cpcoach.model.HintLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface HintRepository extends JpaRepository<Hint, Long> {

    /**
     * Fetch a cached hint for a given problem + level combination.
     * Returns empty if this level hasn't been generated yet — caller
     * should then invoke Claude and persist the result.
     */
    Optional<Hint> findByProblemIdAndLevel(Long problemId, HintLevel level);

    /** Count cached hints for a problem (used before deletion for logging). */
    long countByProblemId(Long problemId);

    /**
     * Delete all cached hints for a problem.
     * Called when a problem's statement is backfilled so that stale hints
     * (generated without the statement) are not served from cache.
     */
    void deleteByProblemId(Long problemId);
}
