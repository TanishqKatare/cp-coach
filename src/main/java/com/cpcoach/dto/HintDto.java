package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class HintDto {

    private Long hintId;
    private int contestId;
    private String problemIndex;
    private String problemName;
    private Integer rating;

    /** "NUDGE", "APPROACH", or "NEAR_SOLUTION" */
    private String level;

    private String content;
    private LocalDateTime generatedAt;

    /**
     * true  — returned from DB cache (no Claude call made)
     * false — freshly generated and now persisted
     */
    private boolean cached;
}
