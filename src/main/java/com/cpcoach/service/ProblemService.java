package com.cpcoach.service;

import com.cpcoach.client.CodeforcesClient;
import com.cpcoach.model.Problem;
import com.cpcoach.repository.ProblemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the "get or fetch" logic for Problems.
 *
 * Extracted from HintService so both HintService and SubmissionService
 * share one implementation rather than duplicating it.
 *
 * Flow: DB cache lookup → Codeforces API fallback → persist and return.
 */
@Service
@RequiredArgsConstructor
public class ProblemService {

    private final ProblemRepository problemRepository;
    private final CodeforcesClient  codeforcesClient;

    /**
     * Return the cached Problem for this (contestId, problemIndex) pair,
     * or fetch it from the Codeforces API, persist it, and return it.
     *
     * @param problemIndex normalised to upper-case by the caller
     */
    @Transactional
    public Problem getOrFetch(int contestId, String problemIndex) {
        return problemRepository
                .findByContestIdAndProblemIndex(contestId, problemIndex)
                .orElseGet(() -> {
                    Problem fetched = codeforcesClient.getProblem(contestId, problemIndex);
                    return problemRepository.save(fetched);
                });
    }
}
