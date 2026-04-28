package com.cpcoach.controller;

import com.cpcoach.dto.HintHistoryDto;
import com.cpcoach.dto.PagedResponse;
import com.cpcoach.dto.SubmissionHistoryDto;
import com.cpcoach.dto.UserStatsDto;
import com.cpcoach.service.UserHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Personal history and stats. Every endpoint is scoped to the authenticated
 * user — there is no API to query another user's data.
 */
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
@Tag(name = "User History", description = "Authenticated user's personal hint and submission history")
public class UserHistoryController {

    private final UserHistoryService userHistoryService;

    @GetMapping("/hints")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "List hints requested by the authenticated user",
        description = """
            Paginated. Default sort: accessedAt DESC (most recent first).

            Query params:
              page  — zero-indexed page number (default 0)
              size  — page size, capped at 100 (default 20)
              sort  — field,direction e.g. accessedAt,desc

            Each row reflects a single access event — if the user requested
            the same hint level for the same problem twice, two rows appear.""",
        responses = {
            @ApiResponse(responseCode = "200", description = "Page of hint history",
                content = @Content(schema = @Schema(implementation = PagedResponse.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated")
        }
    )
    public ResponseEntity<PagedResponse<HintHistoryDto>> getMyHints(
            @Parameter(hidden = true)
            @PageableDefault(size = 20, sort = "accessedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(PagedResponse.from(
                userHistoryService.getHintHistory(boundedSize(pageable))));
    }

    @GetMapping("/submissions")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "List submission analyses run by the authenticated user",
        description = "Paginated. Default sort: accessedAt DESC. " +
                      "Same pagination contract as /hints.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Page of submission history",
                content = @Content(schema = @Schema(implementation = PagedResponse.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated")
        }
    )
    public ResponseEntity<PagedResponse<SubmissionHistoryDto>> getMySubmissions(
            @Parameter(hidden = true)
            @PageableDefault(size = 20, sort = "accessedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(PagedResponse.from(
                userHistoryService.getSubmissionHistory(boundedSize(pageable))));
    }

    @GetMapping("/stats")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Aggregate counters for the authenticated user",
        description = "All counts are computed via DB aggregations — no entity " +
                      "graphs are loaded. distinctProblemsAttempted is the union " +
                      "of problems across both hints and submissions.",
        responses = {
            @ApiResponse(responseCode = "200", description = "User stats",
                content = @Content(schema = @Schema(implementation = UserStatsDto.class))),
            @ApiResponse(responseCode = "401", description = "Not authenticated")
        }
    )
    public ResponseEntity<UserStatsDto> getMyStats() {
        return ResponseEntity.ok(userHistoryService.getStats());
    }

    // -------------------------------------------------------------------------

    /** Cap requested page size at 100, regardless of what the client asked for. */
    private static Pageable boundedSize(Pageable original) {
        if (original.getPageSize() <= 100) return original;
        return org.springframework.data.domain.PageRequest.of(
                original.getPageNumber(), 100, original.getSort());
    }
}
