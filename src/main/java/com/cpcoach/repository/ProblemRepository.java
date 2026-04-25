package com.cpcoach.repository;

import com.cpcoach.model.Problem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ProblemRepository extends JpaRepository<Problem, Long> {

    /**
     * Look up a cached problem by its CF natural key.
     * Used by HintService before falling back to the Codeforces API.
     */
    Optional<Problem> findByContestIdAndProblemIndex(int contestId, String problemIndex);
}
