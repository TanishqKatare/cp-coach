package com.cpcoach.service;

import com.cpcoach.dto.HintHistoryDto;
import com.cpcoach.dto.SubmissionHistoryDto;
import com.cpcoach.dto.UserStatsDto;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Submission;
import com.cpcoach.model.User;
import com.cpcoach.model.UserHintAccess;
import com.cpcoach.model.UserSubmissionAccess;
import com.cpcoach.repository.UserHintAccessRepository;
import com.cpcoach.repository.UserRepository;
import com.cpcoach.repository.UserSubmissionAccessRepository;
import com.cpcoach.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only history queries scoped to the authenticated user.
 *
 * Every query starts from {@code SecurityUtils.getCurrentUser()} — there is
 * no API surface for "give me user X's history". The user_id filter is
 * applied at the repository layer, not via post-filtering, so a malformed
 * query cannot leak another user's data.
 */
@Service
@RequiredArgsConstructor
public class UserHistoryService {

    private final UserRepository                 userRepository;
    private final UserHintAccessRepository       userHintAccessRepository;
    private final UserSubmissionAccessRepository userSubmissionAccessRepository;
    private final SecurityUtils                  securityUtils;

    @Transactional(readOnly = true)
    public Page<HintHistoryDto> getHintHistory(Pageable pageable) {
        User user = currentUser();
        return userHintAccessRepository
                .findByUserId(user.getId(), pageable)
                .map(UserHistoryService::toHintDto);
    }

    @Transactional(readOnly = true)
    public Page<SubmissionHistoryDto> getSubmissionHistory(Pageable pageable) {
        User user = currentUser();
        return userSubmissionAccessRepository
                .findByUserId(user.getId(), pageable)
                .map(UserHistoryService::toSubmissionDto);
    }

    @Transactional(readOnly = true)
    public UserStatsDto getStats() {
        User user = currentUser();
        return UserStatsDto.builder()
                .totalHintsRequested(userHintAccessRepository.countByUserId(user.getId()))
                .totalSubmissionsAnalyzed(userSubmissionAccessRepository.countByUserId(user.getId()))
                .distinctProblemsAttempted(
                        userRepository.countDistinctProblemsAttemptedByUserId(user.getId()))
                .joinedAt(user.getCreatedAt())
                .build();
    }

    // -------------------------------------------------------------------------

    private User currentUser() {
        return securityUtils.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException(
                        "History endpoint requires authentication but no user was found in security context"));
    }

    private static HintHistoryDto toHintDto(UserHintAccess access) {
        Problem p = access.getHint().getProblem();
        return HintHistoryDto.builder()
                .hintId(access.getHint().getId())
                .contestId(p.getContestId())
                .problemIndex(p.getProblemIndex())
                .problemName(p.getName())
                .rating(p.getRating())
                .level(access.getHint().getLevel().name())
                .accessedAt(access.getAccessedAt())
                .build();
    }

    private static SubmissionHistoryDto toSubmissionDto(UserSubmissionAccess access) {
        Submission s = access.getSubmission();
        Problem    p = s.getProblem();
        return SubmissionHistoryDto.builder()
                .submissionId(s.getId())
                .contestId(p.getContestId())
                .problemIndex(p.getProblemIndex())
                .problemName(p.getName())
                .language(s.getLanguage().name())
                .verdict(s.getVerdict().name())
                .bugCategory(s.getBugCategory() != null ? s.getBugCategory().name() : null)
                .subtletyLevel(s.getSubtletyLevel() != null ? s.getSubtletyLevel().name() : null)
                .accessedAt(access.getAccessedAt())
                .build();
    }
}
