package com.cpcoach.service;

import com.cpcoach.client.ClaudeClient;
import com.cpcoach.dto.HintDto;
import com.cpcoach.dto.HintRequest;
import com.cpcoach.model.Hint;
import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;
import com.cpcoach.repository.HintRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class HintService {

    private final ProblemService problemService;
    private final HintRepository hintRepository;
    private final ClaudeClient   claudeClient;

    /**
     * Main entry point.  Flow:
     *   1. Map the 1/2/3 level number to a HintLevel enum (throws on bad input).
     *   2. Load problem from DB cache via ProblemService; falls back to CF API.
     *   3. Return cached hint if one exists at this level — UNLESS a problem
     *      statement was provided, in which case bypass cache so the statement
     *      is actually used (a cached hint generated without the statement would
     *      be stale/generic).
     *   4. Otherwise call Claude, persist the result, return it.
     */
    @Transactional
    public HintDto getHint(HintRequest request) {
        HintLevel level   = levelFromInt(request.getLevel());
        Problem   problem = problemService.getOrFetch(
                request.getContestId(), request.getProblemIndex().toUpperCase());

        boolean hasStatement = request.getProblemStatement() != null
                && !request.getProblemStatement().isBlank();

        if (!hasStatement) {
            Optional<Hint> cached = hintRepository.findByProblemIdAndLevel(problem.getId(), level);
            if (cached.isPresent()) {
                return toDto(cached.get(), true);
            }
        }

        String content = claudeClient.generateHint(problem, level, request.getProblemStatement());

        Hint hint = Hint.builder()
                .problem(problem)
                .level(level)
                .content(content)
                .build();

        return toDto(hintRepository.save(hint), false);
    }

    // -------------------------------------------------------------------------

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
