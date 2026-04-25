package com.cpcoach.controller;

import com.cpcoach.dto.HintDto;
import com.cpcoach.service.HintService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/hints")
@RequiredArgsConstructor
@Tag(name = "Hints", description = "Progressive hint generation for Codeforces problems")
public class HintController {

    private final HintService hintService;

    /**
     * GET /api/v1/hints?contestId=1850&problemIndex=A&level=1
     *
     * @param contestId    numeric Codeforces contest ID
     * @param problemIndex problem letter/index, e.g. "A", "C1" (case-insensitive)
     * @param level        1 = NUDGE, 2 = APPROACH, 3 = NEAR_SOLUTION
     */
    @GetMapping
    @Operation(
        summary = "Get a progressive hint for a Codeforces problem",
        description = """
            Returns a hint at the requested level. Hints are cached — calling the same \
            contestId + problemIndex + level again returns the stored hint instantly \
            without a new Claude API call. Level 1 gives only a guiding question; \
            level 2 names the algorithm; level 3 provides pseudocode guidance."""
    )
    public ResponseEntity<HintDto> getHint(
            @Parameter(description = "Codeforces contest ID", example = "1850")
            @RequestParam int contestId,

            @Parameter(description = "Problem index (A, B, C1, …)", example = "A")
            @RequestParam String problemIndex,

            @Parameter(description = "Hint level: 1=NUDGE, 2=APPROACH, 3=NEAR_SOLUTION", example = "1")
            @RequestParam int level
    ) {
        return ResponseEntity.ok(hintService.getHint(contestId, problemIndex, level));
    }
}
