package com.cpcoach.service;

import com.cpcoach.client.ClaudeClient;
import com.cpcoach.dto.HintDto;
import com.cpcoach.dto.HintRequest;
import com.cpcoach.exception.ProblemNotFoundException;
import com.cpcoach.model.Hint;
import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;
import com.cpcoach.model.User;
import com.cpcoach.model.UserHintAccess;
import com.cpcoach.repository.HintRepository;
import com.cpcoach.repository.UserHintAccessRepository;
import com.cpcoach.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class HintService {

    private final ProblemService             problemService;
    private final HintRepository             hintRepository;
    private final UserHintAccessRepository   userHintAccessRepository;
    private final ClaudeClient               claudeClient;
    private final SecurityUtils              securityUtils;

    /**
     * Main entry point. Flow:
     *   1. Resolve the authenticated user (endpoint requires auth — Stage 4).
     *   2. Map level number to enum.
     *   3. Load problem (DB cache → CF API fallback; statement is auto-fetched).
     *   4. Cache lookup by (problem, level).
     *      - HIT  → record UserHintAccess for the calling user, return DTO with cached=true.
     *      - MISS → call Claude, save Hint, save UserHintAccess in the same transaction,
     *               return DTO with cached=false.
     *
     * The Hint table remains shared across users (one row per problem+level);
     * per-user history lives in UserHintAccess.
     */
    @Transactional
    public HintDto getHint(HintRequest request) {
        User      user    = securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException(
                        "Hint endpoint requires authentication but no user was found in security context"));
        HintLevel level   = levelFromInt(request.getLevel());
        Problem   problem = problemService.getOrFetch(
                request.getContestId(), request.getProblemIndex().toUpperCase());

        Optional<Hint> cached = hintRepository.findByProblemIdAndLevel(problem.getId(), level);
        if (cached.isPresent()) {
            recordAccess(user, cached.get());
            return toDto(cached.get(), true);
        }

        String content = claudeClient.generateHint(problem, level, problem.getStatement());

        Hint hint = hintRepository.save(Hint.builder()
                .problem(problem)
                .level(level)
                .content(content)
                .build());

        recordAccess(user, hint);
        return toDto(hint, false);
    }

    /**
     * Fetch a single hint by its ID for display in the history inline view.
     *
     * Security: returns 404 (not 403) if the hint doesn't exist OR if the
     * authenticated user has no access record for it. This prevents ID enumeration
     * by users who never accessed the hint — the response is identical whether the
     * hint ID is invalid or just not in this user's history.
     *
     * No new UserHintAccess row is created — this is a read-only view of an
     * already-recorded access.
     */
    @Transactional(readOnly = true)
    public HintDto getHintById(Long id) {
        User user = securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException(
                        "Hint endpoint requires authentication but no user was found in security context"));

        Hint hint = hintRepository.findById(id)
                .filter(h -> userHintAccessRepository.existsByUserIdAndHintId(user.getId(), h.getId()))
                .orElseThrow(() -> new ProblemNotFoundException(
                        "Hint " + id + " not found in your history"));

        return toDto(hint, true);   // always cached — it was generated in a prior request
    }

    // -------------------------------------------------------------------------

    /** Persist a row in user_hint_accesses for the (user, hint) pair. */
    private void recordAccess(User user, Hint hint) {
        userHintAccessRepository.save(UserHintAccess.builder()
                .user(user)
                .hint(hint)
                .build());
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
