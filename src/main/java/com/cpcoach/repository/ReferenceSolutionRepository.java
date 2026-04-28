package com.cpcoach.repository;

import com.cpcoach.model.Language;
import com.cpcoach.model.ReferenceSolution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReferenceSolutionRepository extends JpaRepository<ReferenceSolution, Long> {

    /**
     * Fetch all cached reference solutions for this (problem, language) pair.
     * Caller should check size — empty means we have not scraped any yet.
     */
    List<ReferenceSolution> findByProblemIdAndLanguage(Long problemId, Language language);

    boolean existsBySubmissionId(long submissionId);
}
