package com.cpcoach.controller;

import com.cpcoach.dto.HintDto;
import com.cpcoach.dto.HintRequest;
import com.cpcoach.service.HintService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Get a progressive hint for a Codeforces problem",
        description = """
            Returns a coaching hint at the requested level:
              1 = NUDGE        — a single guiding question, no algorithm names
              2 = APPROACH     — names the algorithm, no code
              3 = NEAR_SOLUTION — pseudocode-level walkthrough

            The full problem statement is fetched automatically from the public \
            Codeforces problem page on first use and cached, so callers only need \
            to supply (contestId, problemIndex, level). Hints are cached by \
            (contestId, problemIndex, level).""",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(
                mediaType = "application/json",
                schema = @Schema(implementation = HintRequest.class),
                examples = @ExampleObject(
                    name = "Hint request",
                    summary = "All you need: contestId, problemIndex, and level",
                    value = """
                        {
                          "contestId": 2210,
                          "problemIndex": "C1",
                          "level": 2
                        }"""
                )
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

    @GetMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Fetch a hint by ID (history inline view)",
        description = """
            Returns the full hint content for a hint previously accessed by the
            authenticated user. Used by the history screen to display hint content
            inline without re-submitting a new hint request.

            Returns 404 if the hint ID does not exist OR if the authenticated user
            has no access record for it. The response is identical in both cases
            to prevent ID enumeration.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Hint content",
                content = @Content(schema = @Schema(implementation = HintDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated"),
            @ApiResponse(responseCode = "404", description = "Hint not found in your history")
        }
    )
    public ResponseEntity<HintDto> getHintById(
            @Parameter(description = "Hint ID from history", example = "42")
            @PathVariable Long id) {
        return ResponseEntity.ok(hintService.getHintById(id));
    }
}
