package com.cpcoach.repository;

import com.cpcoach.model.Submission;
import com.cpcoach.model.Verdict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    /**
     * Dedup cache lookup — verdict is part of the key because the same
     * source code can fail with different verdicts (WA vs TLE) and needs
     * a distinct analysis for each failure mode.
     */
    Optional<Submission> findBySourceHashAndProblemIdAndVerdict(
            String sourceHash, Long problemId, Verdict verdict);

    /**
     * Ordered history for a problem — used for future weakness-tracking
     * features (Weekend 3+). Most recent first.
     */
    List<Submission> findByProblemIdOrderByAnalyzedAtDesc(Long problemId);

    /**
     * Weekend 4 backfill: find all rows whose subtlety_level column is still NULL
     * (i.e. inserted before Weekend 4). SubmissionBackfillService parses the raw
     * analysis JSON for each and populates the typed column on first startup.
     */
    List<Submission> findAllBySubtletyLevelIsNull();
}
