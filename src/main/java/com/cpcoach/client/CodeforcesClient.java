package com.cpcoach.client;

import com.cpcoach.exception.ProblemNotFoundException;
import com.cpcoach.model.Problem;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

/**
 * Fetches problem metadata from the Codeforces public API.
 *
 * Endpoint used: contest.standings with count=1 — this returns the full
 * problems array for the contest without downloading leaderboard rows.
 * Much cheaper than /problemset.problems which returns every problem ever.
 */
@Component
public class CodeforcesClient {

    private static final String CF_API_BASE = "https://codeforces.com/api";

    private final RestClient restClient;

    public CodeforcesClient(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl(CF_API_BASE)
                .build();
    }

    /**
     * Fetch metadata for a single CF problem.
     *
     * @param contestId    the numeric contest ID (e.g. 1850)
     * @param problemIndex the problem letter/index (e.g. "A", "C1")
     * @return a transient Problem entity ready to be persisted
     * @throws ProblemNotFoundException if the contest or problem index doesn't exist
     */
    public Problem getProblem(int contestId, String problemIndex) {
        CfStandingsResponse response;
        try {
            response = restClient.get()
                    .uri("/contest.standings?contestId={id}&from=1&count=1&showUnofficial=false",
                            contestId)
                    .retrieve()
                    .body(CfStandingsResponse.class);
        } catch (RestClientException e) {
            throw new ProblemNotFoundException(contestId, problemIndex);
        }

        if (response == null
                || !"OK".equals(response.getStatus())
                || response.getResult() == null
                || response.getResult().getProblems() == null) {
            throw new ProblemNotFoundException(contestId, problemIndex);
        }

        return response.getResult().getProblems().stream()
                .filter(p -> problemIndex.equalsIgnoreCase(p.getIndex()))
                .findFirst()
                .map(dto -> Problem.builder()
                        .contestId(dto.getContestId())
                        .problemIndex(dto.getIndex().toUpperCase())
                        .name(dto.getName())
                        .rating(dto.getRating())
                        .tags(dto.getTags() != null ? dto.getTags() : List.of())
                        .build())
                .orElseThrow(() -> new ProblemNotFoundException(contestId, problemIndex));
    }
}
