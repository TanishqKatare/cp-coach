package com.cpcoach.service;

import com.cpcoach.client.ClaudeHintClient;
import com.cpcoach.client.CodeforcesClient;
import com.cpcoach.dto.HintDto;
import com.cpcoach.model.Hint;
import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;
import com.cpcoach.repository.HintRepository;
import com.cpcoach.repository.ProblemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class HintService {

    private final ProblemRepository problemRepository;
    private final HintRepository    hintRepository;
    private final CodeforcesClient  codeforcesClient;
    private final ClaudeHintClient  claudeHintClient;

    /**
     * Main entry point.  Flow:
     *   1. Map the 1/2/3 level number to a HintLevel enum (throws on bad input).
     *   2. Load problem from DB cache; fall back to Codeforces API and persist.
     *   3. Return cached hint if one exists at this level.
     *   4. Otherwise call Claude, persist the result, return it.
     */
    @Transactional
    public HintDto getHint(int contestId, String problemIndex, int levelNumber) {
        HintLevel level  = levelFromInt(levelNumber);
        Problem   problem = getOrFetchProblem(contestId, problemIndex.toUpperCase());

        Optional<Hint> cached = hintRepository.findByProblemIdAndLevel(problem.getId(), level);
        if (cached.isPresent()) {
            return toDto(cached.get(), true);
        }

        String content = claudeHintClient.generateHint(problem, level);

        Hint hint = Hint.builder()
                .problem(problem)
                .level(level)
                .content(content)
                .build();

        return toDto(hintRepository.save(hint), false);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Return the cached Problem if we've seen this contest+index before,
     * otherwise fetch from the Codeforces API and persist so future requests
     * skip the network round-trip.
     */
    private Problem getOrFetchProblem(int contestId, String problemIndex) {
        return problemRepository
                .findByContestIdAndProblemIndex(contestId, problemIndex)
                .orElseGet(() -> {
                    Problem fetched = codeforcesClient.getProblem(contestId, problemIndex);
                    return problemRepository.save(fetched);
                });
    }

    private static HintLevel levelFromInt(int level) {
        return switch (level) {
            case 1 -> HintLevel.NUDGE;
            case 2 -> HintLevel.APPROACH;
            case 3 -> HintLevel.NEAR_SOLUTION;
            default -> throw new IllegalArgumentException(
                    "level must be 1 (NUDGE), 2 (APPROACH), or 3 (NEAR_SOLUTION). Got: " + level);
        };
    }

    private static HintDto toDto(Hint hint, boolean cached) {
        Problem p = hint.getProblem();
        return HintDto.builder()
                .hintId(hint.getId())
                .contestId(p.getContestId())
                .problemIndex(p.getProblemIndex())
                .problemName(p.getName())
                .rating(p.getRating())
                .level(hint.getLevel().name())
                .content(hint.getContent())
                .generatedAt(hint.getGeneratedAt())
                .cached(cached)
                .build();
    }
}
