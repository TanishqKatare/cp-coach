package com.cpcoach.service;

import com.cpcoach.client.CodeforcesClient;
import com.cpcoach.client.CodeforcesClient.AcSolution;
import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import com.cpcoach.model.ReferenceSolution;
import com.cpcoach.repository.ProblemRepository;
import com.cpcoach.repository.ReferenceSolutionRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Lazy get-or-fetch for analysis-only context: editorial text and accepted
 * reference solutions. Never used by the hint flow — these would spoil the
 * productive struggle. SubmissionService is the only caller.
 *
 * Caching strategy:
 *   - Editorial: stored on Problem.editorial. Fetched at most once per problem.
 *   - AC solutions: stored in reference_solutions, keyed by (problem, language).
 *     Fetched at most once per (problem, language); reused across users.
 */
@Service
@RequiredArgsConstructor
public class ReferenceMaterialsService {

    private static final Logger log = LoggerFactory.getLogger(ReferenceMaterialsService.class);

    /** Number of AC solutions to scrape per (problem, language) pair. */
    private static final int AC_SOLUTIONS_TARGET = 3;

    private final ProblemRepository           problemRepository;
    private final ReferenceSolutionRepository refSolRepository;
    private final CodeforcesClient            codeforcesClient;

    /**
     * Return the editorial text for this problem.
     * If absent, attempt to fetch and cache it; returns null on persistent
     * failure (caller treats null as "no editorial available").
     */
    @Transactional
    public String getOrFetchEditorial(Problem problem) {
        if (problem.getEditorial() != null) {
            return problem.getEditorial();
        }
        log.info("Fetching editorial for problem {}/{} (id={})",
                problem.getContestId(), problem.getProblemIndex(), problem.getId());

        return codeforcesClient
                .fetchEditorial(problem.getContestId(), problem.getProblemIndex())
                .map(text -> {
                    problem.setEditorial(text);
                    problemRepository.save(problem);
                    return text;
                })
                .orElse(null);
    }

    /**
     * Return up to {@link #AC_SOLUTIONS_TARGET} accepted submissions in the
     * user's language. If the cache for this (problem, language) is empty,
     * scrape from the CF status page and persist.
     *
     * Never throws — returns whatever was successfully cached or fetched
     * (possibly an empty list, e.g. for problems with no AC submissions in
     * the requested language).
     */
    @Transactional
    public List<ReferenceSolution> getOrFetchAcSolutions(Problem problem, Language language) {
        List<ReferenceSolution> cached = refSolRepository
                .findByProblemIdAndLanguage(problem.getId(), language);
        if (!cached.isEmpty()) {
            return cached;
        }

        log.info("Scraping {} AC solution(s) for problem {}/{} in {}",
                AC_SOLUTIONS_TARGET, problem.getContestId(), problem.getProblemIndex(), language);

        List<AcSolution> scraped = codeforcesClient.fetchAcSolutions(
                problem.getContestId(),
                problem.getProblemIndex(),
                language,
                AC_SOLUTIONS_TARGET);

        if (scraped.isEmpty()) {
            log.info("No AC solutions found for {}/{} in {} — analysis will run without references",
                    problem.getContestId(), problem.getProblemIndex(), language);
            return List.of();
        }

        // Persist (skip any submissionId we already have, defensively)
        for (AcSolution s : scraped) {
            if (refSolRepository.existsBySubmissionId(s.submissionId())) {
                continue;
            }
            refSolRepository.save(ReferenceSolution.builder()
                    .problem(problem)
                    .language(language)
                    .submissionId(s.submissionId())
                    .sourceCode(s.sourceCode())
                    .build());
        }

        return refSolRepository.findByProblemIdAndLanguage(problem.getId(), language);
    }
}
