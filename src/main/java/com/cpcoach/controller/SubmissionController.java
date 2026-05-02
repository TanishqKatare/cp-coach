package com.cpcoach.controller;

import com.cpcoach.dto.AnalyzeSubmissionRequest;
import com.cpcoach.dto.SubmissionAnalysisResponse;
import com.cpcoach.service.SubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/submissions")
@RequiredArgsConstructor
@Tag(name = "Submissions", description = "Submission failure analysis — diagnose why your code got WA/TLE/MLE/RE")
public class SubmissionController {

    private final SubmissionService submissionService;

    /**
     * POST /api/v1/submissions/analyze
     *
     * Accepts multipart/form-data so Swagger UI renders each field as its own
     * input box — paste source code directly into the sourceCode textarea without
     * any JSON escaping. Enum fields render as dropdowns.
     *
     * Responses are cached by (sourceHash, problemId, verdict) — submitting
     * the same code + same verdict again returns instantly from DB.
     */
    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Analyse a failed submission",
        description = """
            Diagnoses a failed Codeforces submission and returns a structured \
            coaching report: what the code is trying to do, why it fails for \
            the given verdict, and a hint toward the fix (never corrected code).

            The problem statement, editorial, and accepted reference solutions \
            in the same language are fetched automatically from Codeforces and \
            used as ground truth for the diagnosis.

            Results are cached: sending the same source code + verdict for the \
            same problem returns the stored analysis instantly without a new \
            Claude API call (`cached: true` in the response).

            Source code limit: 10 KB. Exceeding this returns 413.""",
        responses = {
            @ApiResponse(responseCode = "200",
                description = "Analysis complete (fresh or from cache)",
                content = @Content(schema = @Schema(implementation = SubmissionAnalysisResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation failure — missing/invalid field or bad enum value"),
            @ApiResponse(responseCode = "404", description = "Contest or problem index not found on Codeforces"),
            @ApiResponse(responseCode = "413", description = "Source code exceeds 10 KB limit"),
            @ApiResponse(responseCode = "502", description = "Claude API error or returned malformed JSON")
        }
    )
    public ResponseEntity<SubmissionAnalysisResponse> analyze(
            @Valid @ModelAttribute AnalyzeSubmissionRequest request) {
        return ResponseEntity.ok(submissionService.analyzeSubmission(request));
    }

    @GetMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Fetch a submission analysis by ID (history inline view)",
        description = """
            Returns the full analysis for a submission previously triggered by the
            authenticated user. Used by the history screen to display analysis content
            inline without re-submitting source code.

            Returns 404 if the submission ID does not exist OR if the authenticated user
            has no access record for it. The response is identical in both cases
            to prevent ID enumeration.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Submission analysis",
                content = @Content(schema = @Schema(implementation = SubmissionAnalysisResponse.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated"),
            @ApiResponse(responseCode = "404", description = "Submission not found in your history"),
            @ApiResponse(responseCode = "502", description = "Stored analysis JSON is corrupt")
        }
    )
    public ResponseEntity<SubmissionAnalysisResponse> getSubmissionById(
            @Parameter(description = "Submission ID from history", example = "17")
            @PathVariable Long id) {
        return ResponseEntity.ok(submissionService.getSubmissionById(id));
    }
}
