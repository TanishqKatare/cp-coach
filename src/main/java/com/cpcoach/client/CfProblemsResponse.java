package com.cpcoach.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * Deserialisation envelope for:
 *   GET https://codeforces.com/api/problemset.problems
 *
 * This is a public endpoint — no API key or auth cookie needed.
 * It returns all ~11k CF problems in one shot; we filter client-side
 * by contestId + index. Only result.problems is used; everything else
 * (problemStatistics, etc.) is ignored.
 *
 * Note: contest.standings would be more targeted but requires authentication.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class CfProblemsResponse {

    private String status;
    private Result result;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class Result {
        private List<CfProblemDto> problems;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class CfProblemDto {
        private int contestId;
        private String index;      // "A", "B", "C1", etc.
        private String name;
        private Integer rating;    // nullable — some problems are unrated
        private List<String> tags;
    }
}
