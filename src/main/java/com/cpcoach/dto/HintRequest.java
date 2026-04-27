package com.cpcoach.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class HintRequest {

    @Min(value = 1, message = "contestId must be a positive integer")
    private int contestId;

    @NotBlank(message = "problemIndex must not be blank")
    @Size(max = 3, message = "problemIndex must be at most 3 characters (e.g. A, B, C1)")
    private String problemIndex;

    @Min(value = 1, message = "level must be 1 (NUDGE), 2 (APPROACH), or 3 (NEAR_SOLUTION)")
    @Max(value = 3, message = "level must be 1 (NUDGE), 2 (APPROACH), or 3 (NEAR_SOLUTION)")
    private int level;

    /**
     * The full problem statement, copied from the Codeforces problem page.
     *
     * Optional — omit for well-known problems Claude already knows from training.
     * Required for recent contests (post Claude training cutoff) to get accurate
     * hints rather than generic advice.
     *
     * When provided, the hint cache is bypassed — the statement is treated as
     * extra context that produces a tailored response.
     */
    @Size(max = 8192, message = "problemStatement must not exceed 8192 characters")
    private String problemStatement;
}
