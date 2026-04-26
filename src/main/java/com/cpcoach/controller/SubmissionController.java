package com.cpcoach.controller;

import com.cpcoach.dto.AnalyzeSubmissionRequest;
import com.cpcoach.dto.SubmissionAnalysisResponse;
import com.cpcoach.service.SubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
     * Accepts a failed Codeforces submission and returns a structured
     * diagnosis: what the code tries to do, why it failed, and a coaching
     * hint toward the fix (never the corrected code itself).
     *
     * Responses are cached by (sourceHash, problemId, verdict) — submitting
     * the same code + same verdict again returns instantly from DB.
     */
    @PostMapping("/analyze")
    @Operation(
        summary = "Analyse a failed submission",
        description = """
            Diagnoses a failed Codeforces submission and returns a structured \
            coaching report. The report includes what the code is trying to do, \
            why it fails for the given verdict, a hint toward the fix, and \
            confidence/subtlety metadata.

            Results are cached: sending the same source code + verdict for the \
            same problem returns the stored analysis instantly without a new \
            Claude API call (indicated by `cached: true` in the response).

            Source code limit: 10 KB. Exceeding this returns 413.""",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(
                mediaType = "application/json",
                schema = @Schema(implementation = AnalyzeSubmissionRequest.class),
                examples = @ExampleObject(
                    name = "Buggy remove-one-inversion check (WA)",
                    summary = "Classic off-by-one on a sorting problem",
                    value = """
                        {
                          "contestId": 1850,
                          "problemIndex": "A",
                          "language": "JAVA",
                          "verdict": "WRONG_ANSWER",
                          "failingTest": "1\\n3\\n3 1 2",
                          "sourceCode": "import java.util.*;\\npublic class Main {\\n    public static void main(String[] args) {\\n        Scanner sc = new Scanner(System.in);\\n        int t = sc.nextInt();\\n        while (t-- > 0) {\\n            int n = sc.nextInt();\\n            int[] a = new int[n];\\n            for (int i = 0; i < n; i++) a[i] = sc.nextInt();\\n            int cnt = 0;\\n            for (int i = 0; i < n - 1; i++) {\\n                if (a[i] > a[i+1]) cnt++;\\n            }\\n            System.out.println(cnt <= 1 ? \\"YES\\" : \\"NO\\");\\n        }\\n    }\\n}"
                        }"""
                )
            )
        ),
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
            @Valid @RequestBody AnalyzeSubmissionRequest request) {
        return ResponseEntity.ok(submissionService.analyzeSubmission(request));
    }
}
