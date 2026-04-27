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
}
