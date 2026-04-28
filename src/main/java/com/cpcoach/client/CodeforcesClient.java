package com.cpcoach.client;

import com.cpcoach.exception.CodeforcesApiException;
import com.cpcoach.exception.ProblemNotFoundException;
import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Codeforces integration — JSON API for metadata, HTML scraping for everything
 * else (statement, editorial, accepted submissions).
 *
 * Public surface used by services:
 *   - getProblem               metadata via /api/problemset.problems
 *   - fetchStatement           scrape problem page
 *   - fetchEditorial           scrape editorial blog from problem page
 *   - fetchAcSolutions         scrape N short accepted submissions for a language
 *
 * Why not contest.standings?
 *   That API endpoint requires authentication even for public contests.
 *   The problem-set HTML pages are fully public, so we use those instead.
 */
@Component
public class CodeforcesClient {

    private static final Logger log = LoggerFactory.getLogger(CodeforcesClient.class);

    private static final String CF_API_BASE     = "https://codeforces.com/api";
    private static final String CF_BASE         = "https://codeforces.com";
    private static final String CF_PROBLEM_BASE = "https://codeforces.com/contest";
    private static final String UA              = "Mozilla/5.0 (compatible; CP-Coach/1.0; +https://github.com/cp-coach)";
    private static final int    HTTP_TIMEOUT_MS = 10_000;

    private final RestClient restClient;

    public CodeforcesClient(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl(CF_API_BASE)
                .build();
    }

    // -------------------------------------------------------------------------
    // Metadata (JSON API)
    // -------------------------------------------------------------------------

    /**
     * Fetch metadata for a single CF problem.
     *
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
    // CF handle verification
    // -------------------------------------------------------------------------

    /**
     * Check whether a Codeforces user with this handle exists, by hitting
     * {@code /api/user.info?handles=...}.
     *
     * Three possible outcomes:
     *   - 2xx with status=OK     → true  (handle exists)
     *   - 4xx (typically 400)    → false (CF says handle not found)
     *   - 5xx or I/O error       → CodeforcesApiException (CF itself is down)
     *
     * Distinguishing "doesn't exist" from "CF is unreachable" matters because
     * the first is the user's fault (400) and the second is ours / CF's (502).
     */
    public boolean verifyHandleExists(String handle) {
        try {
            CfStatusResponse response = restClient.get()
                    .uri("/user.info?handles={h}", handle)
                    .retrieve()
                    .body(CfStatusResponse.class);
            return response != null && "OK".equals(response.getStatus());
        } catch (HttpClientErrorException e) {
            // CF returns 400 when the handle doesn't exist — not an error,
            // just a definitive "no".
            log.debug("CF returned 4xx for handle '{}': {}", handle, e.getStatusCode());
            return false;
        } catch (RestClientException e) {
            // 5xx, timeout, DNS failure, etc. — CF itself is the problem.
            throw new CodeforcesApiException(
                    "Codeforces API is unavailable: " + e.getMessage(), e);
        }
    }

    // -------------------------------------------------------------------------
    // Problem statement
    // -------------------------------------------------------------------------

    /**
     * Scrape the full problem statement from the Codeforces problem page.
     * Best-effort — returns empty on any failure with a WARN log.
     */
    public Optional<String> fetchStatement(int contestId, String problemIndex) {
        String url = problemUrl(contestId, problemIndex);
        try {
            Document doc = connect(url).get();
            Element statementDiv = doc.selectFirst("div.problem-statement");
            if (statementDiv == null) {
                log.warn("No .problem-statement div found at {}", url);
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

    // -------------------------------------------------------------------------
    // Editorial
    // -------------------------------------------------------------------------

    /**
     * Scrape the editorial / tutorial for a problem.
     *
     * Strategy:
     *   1. Open the problem page.
     *   2. Find a sidebar link whose text contains "Tutorial" or "Editorial"
     *      and whose href points to /blog/entry/...
     *   3. Open the blog post; extract the {@code .ttypography} content.
     *
     * The same blog post covers every problem in the contest. We return the
     * full editorial text (truncated for token budget). Claude is told in
     * the prompt to find the relevant section.
     */
    public Optional<String> fetchEditorial(int contestId, String problemIndex) {
        String problemPageUrl = problemUrl(contestId, problemIndex);
        try {
            Document problemPage = connect(problemPageUrl).get();

            // Sidebar links in the "Contest materials" box
            Elements links = problemPage.select("div#sidebar a[href*=/blog/entry/]");
            String editorialHref = null;
            for (Element link : links) {
                String txt = link.text().toLowerCase();
                if (txt.contains("tutorial") || txt.contains("editorial")) {
                    editorialHref = link.attr("href");
                    break;
                }
            }
            if (editorialHref == null) {
                log.info("No editorial link found on {} — problem may not have a published editorial yet",
                        problemPageUrl);
                return Optional.empty();
            }

            String blogUrl = editorialHref.startsWith("http") ? editorialHref : CF_BASE + editorialHref;
            Document blog = connect(blogUrl).get();

            // The blog body is in .ttypography. Take everything inside.
            Element body = blog.selectFirst("div.ttypography");
            if (body == null) {
                log.warn("No .ttypography body found at editorial {}", blogUrl);
                return Optional.empty();
            }

            // Use whitespace-collapsed text for compactness; preserves $$$math$$$.
            String text = body.text().strip();

            // Cap to 12k chars — covers the longest editorials and keeps prompt cost bounded.
            // (One editorial covers a whole contest, so this is fine even with 8 problems.)
            if (text.length() > 12_000) {
                text = text.substring(0, 12_000) + "\n... [editorial truncated]";
            }

            log.debug("Fetched editorial for {}/{} from {} ({} chars)",
                    contestId, problemIndex, blogUrl, text.length());
            return Optional.of(text);

        } catch (Exception e) {
            log.warn("Failed to fetch editorial for {}/{}: {}", contestId, problemIndex, e.getMessage());
            return Optional.empty();
        }
    }

    // -------------------------------------------------------------------------
    // Accepted submissions
    // -------------------------------------------------------------------------

    /**
     * Scrape up to {@code maxCount} short accepted submissions for this problem
     * in the given language.
     *
     * Strategy: pull the problem's status page (publicly visible), iterate rows
     * looking for rows where verdict = Accepted AND language matches the user's
     * language, fetch each submission's source from /contest/.../submission/N.
     *
     * Returns whatever we successfully fetch — could be empty if the problem
     * has no AC submissions in this language, or fewer than maxCount if we
     * hit timeouts on individual submission pages.
     */
    public List<AcSolution> fetchAcSolutions(int contestId, String problemIndex,
                                             Language language, int maxCount) {
        String statusUrl = CF_BASE + "/problemset/status/" + contestId + "/problem/" + problemIndex;
        List<AcSolution> results = new ArrayList<>();
        try {
            Document statusPage = connect(statusUrl).get();
            Elements rows = statusPage.select("table.status-frame-datatable tr[data-submission-id]");
            log.debug("Status page {} has {} submission rows", statusUrl, rows.size());

            for (Element row : rows) {
                if (results.size() >= maxCount) break;

                // Verdict cell — must be "Accepted"
                Element verdictCell = row.selectFirst("span.verdict-accepted");
                if (verdictCell == null) continue;

                // Language cell — match against our enum
                Elements cells = row.select("td");
                if (cells.size() < 5) continue;
                String langCellText = cells.get(4).text();   // 0=#  1=when  2=who  3=problem  4=lang
                if (!languageMatches(langCellText, language)) continue;

                String submissionId = row.attr("data-submission-id");
                if (submissionId.isBlank()) continue;

                fetchSubmissionSource(contestId, submissionId)
                        .ifPresent(src -> results.add(
                                new AcSolution(Long.parseLong(submissionId), src)));
            }

            log.debug("Fetched {} AC solution(s) for {}/{} in {}",
                    results.size(), contestId, problemIndex, language);
            return results;

        } catch (Exception e) {
            log.warn("Failed to fetch AC solutions for {}/{} ({}): {}",
                    contestId, problemIndex, language, e.getMessage());
            return results;     // partial OK
        }
    }

    /** Fetch a single submission's source code from the public submission page. */
    private Optional<String> fetchSubmissionSource(int contestId, String submissionId) {
        String url = CF_PROBLEM_BASE + "/" + contestId + "/submission/" + submissionId;
        try {
            Document doc = connect(url).get();
            Element pre = doc.selectFirst("pre#program-source-text");
            if (pre == null) {
                log.warn("No #program-source-text element at {}", url);
                return Optional.empty();
            }
            String src = pre.text();    // text() preserves CF-rendered code
            if (src.isBlank()) return Optional.empty();
            return Optional.of(src);
        } catch (Exception e) {
            log.warn("Failed to fetch submission source from {}: {}", url, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Loose match between CF language label (e.g. "GNU G++17 7.3.0", "Java 17 64bit",
     * "Python 3.11", "PyPy 3-64") and our coarse Language enum.
     */
    private static boolean languageMatches(String cfLangLabel, Language target) {
        String s = cfLangLabel.toLowerCase();
        return switch (target) {
            case JAVA   -> s.contains("java") && !s.contains("javascript");
            case CPP    -> s.contains("c++") || s.contains("g++") || s.contains("clang++");
            case PYTHON -> s.contains("python") || s.contains("pypy");
            case OTHER  -> true;     // accept anything when the user's lang is OTHER
        };
    }

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    /** One Jsoup connection builder used for every scrape, with consistent UA + timeout. */
    private static Connection connect(String url) {
        return Jsoup.connect(url)
                .userAgent(UA)
                .timeout(HTTP_TIMEOUT_MS);
    }

    private static String problemUrl(int contestId, String problemIndex) {
        return CF_PROBLEM_BASE + "/" + contestId + "/problem/" + problemIndex;
    }

    /** Lightweight pair returned from {@link #fetchAcSolutions}. */
    public record AcSolution(long submissionId, String sourceCode) {}
}
