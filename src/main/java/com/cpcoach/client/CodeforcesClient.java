package com.cpcoach.client;

import com.cpcoach.exception.ProblemNotFoundException;
import com.cpcoach.model.Problem;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Optional;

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

    private static final Logger log = LoggerFactory.getLogger(CodeforcesClient.class);

    private static final String CF_API_BASE     = "https://codeforces.com/api";
    private static final String CF_PROBLEM_BASE = "https://codeforces.com/contest";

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

    // -------------------------------------------------------------------------
    // Problem statement scraping
    // -------------------------------------------------------------------------

    /**
     * Scrape the full problem statement from the Codeforces problem page.
     *
     * URL pattern: https://codeforces.com/contest/{contestId}/problem/{index}
     *
     * The page's {@code .problem-statement} div contains the problem title,
     * constraints, input/output specification, sample tests, and notes — all
     * of which are useful context for Claude. We extract the plain text (Jsoup
     * strips HTML tags). Codeforces uses {@code $$$} as math delimiters; these
     * are preserved as-is and Claude handles them correctly.
     *
     * The method is best-effort: any network or parse failure returns
     * {@code Optional.empty()} with a WARN log so the caller can fall back to
     * generating hints without a statement rather than failing the request.
     *
     * @return the statement text, or empty if unavailable
     */
    public Optional<String> fetchStatement(int contestId, String problemIndex) {
        String url = CF_PROBLEM_BASE + "/" + contestId + "/problem/" + problemIndex;
        try {
            Document doc = Jsoup.connect(url)
                    .userAgent("Mozilla/5.0 (compatible; CP-Coach/1.0; +https://github.com/cp-coach)")
                    .timeout(10_000)
                    .get();

            Element statementDiv = doc.selectFirst("div.problem-statement");
            if (statementDiv == null) {
                log.warn("No .problem-statement div found at {} — problem page structure may have changed", url);
                return Optional.empty();
            }

            String text = statementDiv.text().strip();
            if (text.isBlank()) {
                log.warn("Empty text extracted from .problem-statement at {}", url);
                return Optional.empty();
            }

            log.debug("Fetched problem statement for {}/{} ({} chars)", contestId, problemIndex, text.length());
            return Optional.of(text);

        } catch (Exception e) {
            log.warn("Failed to fetch problem statement from {}: {}", url, e.getMessage());
            return Optional.empty();
        }
    }
}
