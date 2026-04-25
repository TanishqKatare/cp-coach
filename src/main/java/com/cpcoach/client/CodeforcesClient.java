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
 * Endpoint: GET /api/problemset.problems
 *   - No authentication required.
 *   - Returns all ~11k CF problems; we filter by (contestId, index) locally.
 *   - Results are cached in the DB after first fetch, so this only fires
 *     once per unique problem across all users.
 *
 * Why not contest.standings?
 *   That endpoint would be more targeted, but it requires an authenticated
 *   session even for public contests — it rejected requests with
 *   "you have to be authenticated to use this method".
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
     * @param contestId    numeric contest ID (e.g. 1850)
     * @param problemIndex problem letter, case-insensitive (e.g. "A", "C1")
     * @return a transient Problem entity ready to be persisted
     * @throws ProblemNotFoundException if the contest or index doesn't exist
     */
    public Problem getProblem(int contestId, String problemIndex) {
        CfProblemsResponse response;
        try {
            response = restClient.get()
                    .uri("/problemset.problems")
                    .retrieve()
                    .body(CfProblemsResponse.class);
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
                .filter(p -> p.getContestId() == contestId
                          && problemIndex.equalsIgnoreCase(p.getIndex()))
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
