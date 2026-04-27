package com.cpcoach.service;

import com.cpcoach.client.CodeforcesClient;
import com.cpcoach.model.Problem;
import com.cpcoach.repository.HintRepository;
import com.cpcoach.repository.ProblemRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the "get or fetch" logic for Problems.
 *
 * Extracted from HintService so both HintService and SubmissionService
 * share one implementation rather than duplicating it.
 *
 * Flow:
 *   1. DB cache lookup.
 *   2. If found and statement is missing (pre-statement-feature row):
 *      backfill statement from CF, delete stale cached hints so they
 *      get regenerated with the statement on the next request.
 *   3. If not found: fetch metadata from CF API, fetch statement,
 *      persist and return.
 */
@Service
@RequiredArgsConstructor
public class ProblemService {

    private static final Logger log = LoggerFactory.getLogger(ProblemService.class);

    private final ProblemRepository problemRepository;
    private final HintRepository    hintRepository;
    private final CodeforcesClient  codeforcesClient;

    /**
     * Return the cached Problem for this (contestId, problemIndex) pair,
     * or fetch it from Codeforces, persist it, and return it.
     *
     * The problem statement is fetched automatically and stored on the entity
     * so downstream services can pass it to Claude without any user input.
     *
     * @param problemIndex normalised to upper-case by the caller
     */
    @Transactional
    public Problem getOrFetch(int contestId, String problemIndex) {
        return problemRepository
                .findByContestIdAndProblemIndex(contestId, problemIndex)
                .map(existing -> backfillStatementIfMissing(existing, contestId, problemIndex))
                .orElseGet(() -> fetchAndPersist(contestId, problemIndex));
    }

    // -------------------------------------------------------------------------

    /**
     * If an existing problem row has no statement (created before the
     * statement-scraping feature was added), fetch it now.
     *
     * Also deletes any cached hints for this problem so they get regenerated
     * with the statement — a hint produced without the statement may be generic
     * or wrong, and we don't want to keep serving it from cache.
     */
    private Problem backfillStatementIfMissing(Problem problem, int contestId, String problemIndex) {
        if (problem.getStatement() != null) {
            return problem;          // already have it
        }

        log.info("Backfilling statement for problem {}/{} (id={})",
                contestId, problemIndex, problem.getId());

        codeforcesClient.fetchStatement(contestId, problemIndex).ifPresent(stmt -> {
            problem.setStatement(stmt);
            problemRepository.save(problem);

            // Purge stale hints so they're regenerated with the statement
            long deleted = hintRepository.countByProblemId(problem.getId());
            if (deleted > 0) {
                hintRepository.deleteByProblemId(problem.getId());
                log.info("Deleted {} stale cached hint(s) for problem {}/{} — " +
                         "they will be regenerated with the statement",
                        deleted, contestId, problemIndex);
            }
        });

        return problem;
    }

    /** Full fetch path: metadata + statement, then persist. */
    private Problem fetchAndPersist(int contestId, String problemIndex) {
        Problem problem = codeforcesClient.getProblem(contestId, problemIndex);

        codeforcesClient.fetchStatement(contestId, problemIndex)
                .ifPresentOrElse(
                        stmt -> {
                            problem.setStatement(stmt);
                            log.debug("Statement fetched for new problem {}/{} ({} chars)",
                                    contestId, problemIndex, stmt.length());
                        },
                        () -> log.warn("Could not fetch statement for new problem {}/{}; " +
                                       "Claude will operate without it", contestId, problemIndex)
                );

        return problemRepository.save(problem);
    }
}
