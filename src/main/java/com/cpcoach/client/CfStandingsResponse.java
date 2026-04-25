package com.cpcoach.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * Deserialisation envelope for:
 *   GET https://codeforces.com/api/contest.standings?contestId=X&from=1&count=1
 *
 * We only care about result.problems; everything else is ignored.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class CfStandingsResponse {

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
