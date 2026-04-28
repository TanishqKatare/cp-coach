package com.cpcoach.service;

import com.cpcoach.client.ClaudeClient;
import com.cpcoach.dto.AnalyzeSubmissionRequest;
import com.cpcoach.dto.SubmissionAnalysisResponse;
import com.cpcoach.exception.AnalysisParseException;
import com.cpcoach.exception.SourceTooLargeException;
import com.cpcoach.model.BugCategory;
import com.cpcoach.model.Problem;
import com.cpcoach.model.ReferenceSolution;
import com.cpcoach.model.Submission;
import com.cpcoach.repository.SubmissionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SubmissionService {

    /** 10 KB — enforced in bytes to account for multi-byte characters. */
    static final int MAX_SOURCE_BYTES = 10 * 1024;

    private final SubmissionRepository       submissionRepository;
    private final ProblemService             problemService;
    private final ReferenceMaterialsService  referenceMaterialsService;
    private final ClaudeClient               claudeClient;
    private final ObjectMapper               objectMapper;

    /**
     * Analyse a failed submission.  Full flow:
     *
     *   1. Size check — throw SourceTooLargeException (413) if over 10 KB.
     *   2. Normalise source and compute SHA-256 for dedup.
     *   3. Resolve Problem via ProblemService (DB cache → CF API fallback).
     *   4. Dedup lookup by (sourceHash, problemId, verdict) — return cached
     *      analysis instantly if found, no Claude call.
     *   5. Fetch editorial + accepted reference solutions (lazy, cached).
     *   6. Call Claude with full context; receive raw JSON.
     *   7. Parse JSON — throw AnalysisParseException (502) on malformed output
     *      rather than persisting garbage.
     *   8. Persist Submission row and return the response.
     */
    @Transactional
    public SubmissionAnalysisResponse analyzeSubmission(AnalyzeSubmissionRequest request) {

        // 1. Size check (before any network calls)
        byte[] sourceBytes = request.getSourceCode().getBytes(StandardCharsets.UTF_8);
        if (sourceBytes.length > MAX_SOURCE_BYTES) {
            throw new SourceTooLargeException(sourceBytes.length);
        }

        // 2. Normalise + hash
        String normalised = normalise(request.getSourceCode());
        String sourceHash = sha256(normalised);

        // 3. Resolve problem
        Problem problem = problemService.getOrFetch(
                request.getContestId(),
                request.getProblemIndex().toUpperCase());

        // 4. Dedup cache lookup
        Optional<Submission> cached = submissionRepository
                .findBySourceHashAndProblemIdAndVerdict(
                        sourceHash, problem.getId(), request.getVerdict());
        if (cached.isPresent()) {
            return toResponse(cached.get(), true);
        }

        // 5. Fetch editorial + accepted reference solutions (lazy, cached per problem/language).
        //    Both are best-effort — null/empty is fine, Claude degrades gracefully.
        String editorial = referenceMaterialsService.getOrFetchEditorial(problem);

        List<String> referenceSources = referenceMaterialsService
                .getOrFetchAcSolutions(problem, request.getLanguage())
                .stream()
                .map(ReferenceSolution::getSourceCode)
                .toList();

        // 6. Call Claude with full context.
        String rawJson = claudeClient.analyzeSubmission(
                problem,
                request.getSourceCode(),
                request.getLanguage(),
                request.getVerdict(),
                request.getFailingTest(),
                problem.getStatement(),
                editorial,
                referenceSources);

        // 7. Parse — fail loudly before touching the DB
        ParsedAnalysis parsed = parseAnalysis(rawJson);

        // 8. Persist and return
        Submission submission = Submission.builder()
                .problem(problem)
                .sourceCode(request.getSourceCode())
                .language(request.getLanguage())
                .verdict(request.getVerdict())
                .sourceHash(sourceHash)
                .analysis(rawJson)
                .bugCategory(toBugCategory(parsed.bugCategory()))
                .build();

        return toResponse(submissionRepository.save(submission), false);
    }

    // -------------------------------------------------------------------------
    // Source normalisation + hashing
    // -------------------------------------------------------------------------

    /**
     * Normalise source code before hashing so cosmetic differences
     * (trailing spaces, CRLF vs LF) don't generate separate cache entries.
     *
     * Rules:
     *   - Trim trailing whitespace from every line.
     *   - Normalise all line endings to LF.
     *   - Strip a single trailing newline.
     */
    static String normalise(String source) {
        return Arrays.stream(source.split("\\r?\\n", -1))
                .map(line -> line.stripTrailing())
                .collect(Collectors.joining("\n"))
                .stripTrailing();
    }

    static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandated by the Java spec — this cannot happen
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    // -------------------------------------------------------------------------
    // JSON parsing
    // -------------------------------------------------------------------------

    private record ParsedAnalysis(
            String summary,
            String bugCategory,
            String rootCause,
            String fixHint,
            String subtletyLevel,
            String confidence
    ) {}

    private ParsedAnalysis parseAnalysis(String rawJson) {
        JsonNode node;
        try {
            node = objectMapper.readTree(rawJson);
        } catch (Exception e) {
            throw new AnalysisParseException(
                    "Claude returned malformed JSON — cannot parse analysis. " +
                    "Raw response (first 300 chars): " +
                    rawJson.substring(0, Math.min(rawJson.length(), 300)), e);
        }

        // Validate all required fields are present
        for (String field : new String[]{"summary", "bugCategory", "rootCause",
                                         "fixHint", "subtletyLevel", "confidence"}) {
            if (!node.has(field) || node.get(field).isNull()) {
                throw new AnalysisParseException(
                        "Claude analysis JSON is missing required field: '" + field + "'");
            }
        }

        return new ParsedAnalysis(
                node.get("summary").asText(),
                node.get("bugCategory").asText(),
                node.get("rootCause").asText(),
                node.get("fixHint").asText(),
                node.get("subtletyLevel").asText(),
                node.get("confidence").asText()
        );
    }

    /**
     * Convert Claude's bugCategory string to the enum.
     * Falls back to OTHER if Claude returns an unrecognised value rather than
     * blowing up — the raw string is still stored in analysis JSON for inspection.
     */
    private static BugCategory toBugCategory(String raw) {
        try {
            return BugCategory.valueOf(raw.toUpperCase().replace(' ', '_'));
        } catch (IllegalArgumentException e) {
            return BugCategory.OTHER;
        }
    }

    // -------------------------------------------------------------------------
    // Response mapping
    // -------------------------------------------------------------------------

    private SubmissionAnalysisResponse toResponse(Submission s, boolean cached) {
        ParsedAnalysis parsed = parseStoredAnalysis(s.getAnalysis());
        return SubmissionAnalysisResponse.builder()
                .submissionId(s.getId())
                .problemId(s.getProblem().getId())
                .problemName(s.getProblem().getName())
                .language(s.getLanguage().name())
                .verdict(s.getVerdict().name())
                .analyzedAt(s.getAnalyzedAt())
                .cached(cached)
                .summary(parsed.summary())
                .bugCategory(s.getBugCategory().name())   // typed enum, not raw string
                .rootCause(parsed.rootCause())
                .fixHint(parsed.fixHint())
                .subtletyLevel(parsed.subtletyLevel())
                .confidence(parsed.confidence())
                .build();
    }

    /**
     * Re-parse stored JSON when serving from cache.
     * The stored JSON was validated before persistence, so parse failures
     * here indicate data corruption — propagate as AnalysisParseException.
     * Uses the injected ObjectMapper (same Spring-configured instance).
     */
    private ParsedAnalysis parseStoredAnalysis(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return new ParsedAnalysis(
                    node.get("summary").asText(),
                    node.get("bugCategory").asText(),
                    node.get("rootCause").asText(),
                    node.get("fixHint").asText(),
                    node.get("subtletyLevel").asText(),
                    node.get("confidence").asText()
            );
        } catch (Exception e) {
            throw new AnalysisParseException(
                    "Stored analysis JSON is corrupt for this submission", e);
        }
    }
}
