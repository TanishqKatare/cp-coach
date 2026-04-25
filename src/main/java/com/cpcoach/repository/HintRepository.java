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
}
