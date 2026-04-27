package com.cpcoach.controller;

import com.cpcoach.dto.HintDto;
import com.cpcoach.dto.HintRequest;
import com.cpcoach.service.HintService;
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
@RequestMapping("/api/v1/hints")
@RequiredArgsConstructor
@Tag(name = "Hints", description = "Progressive hint generation for Codeforces problems")
public class HintController {

    private final HintService hintService;

    @PostMapping
    @Operation(
        summary = "Get a progressive hint for a Codeforces problem",
        description = """
            Returns a coaching hint at the requested level:
              1 = NUDGE        — a single guiding question, no algorithm names
              2 = APPROACH     — names the algorithm, no code
              3 = NEAR_SOLUTION — pseudocode-level walkthrough

            Hints are cached by (contestId, problemIndex, level). \
            If `problemStatement` is provided the cache is bypassed so the \
            statement is guaranteed to be used — paste it for any contest \
            that postdates Claude's training cutoff (recent rounds).""",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(
                mediaType = "application/json",
                schema = @Schema(implementation = HintRequest.class),
                examples = {
                    @ExampleObject(
                        name = "Known problem (no statement needed)",
                        summary = "Classic CF problem Claude knows from training",
                        value = """
                            {
                              "contestId": 1850,
                              "problemIndex": "A",
                              "level": 1
                            }"""
                    ),
                    @ExampleObject(
                        name = "Recent problem (statement provided)",
                        summary = "Post-training-cutoff contest — paste the statement",
                        value = """
                            {
                              "contestId": 2210,
                              "problemIndex": "C1",
                              "level": 2,
                              "problemStatement": "Given n integers a[1..n] and upper bounds b[1..n], you may replace a[i] with any integer in [1, b[i]]. Maximize the number of elements you change such that the GCD of adjacent pairs matches specific conditions. [paste full statement here]"
                            }"""
                    )
                }
            )
        ),
        responses = {
            @ApiResponse(responseCode = "200",
                description = "Hint returned (fresh or cached)",
                content = @Content(schema = @Schema(implementation = HintDto.class))),
            @ApiResponse(responseCode = "400", description = "Validation failure — missing/invalid field"),
            @ApiResponse(responseCode = "404", description = "Contest or problem index not found on Codeforces"),
            @ApiResponse(responseCode = "502", description = "Claude API error")
        }
    )
    public ResponseEntity<HintDto> getHint(@Valid @RequestBody HintRequest request) {
        return ResponseEntity.ok(hintService.getHint(request));
    }
}
