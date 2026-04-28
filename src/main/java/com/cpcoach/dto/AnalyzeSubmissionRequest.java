package com.cpcoach.dto;

import com.cpcoach.model.Language;
import com.cpcoach.model.Verdict;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AnalyzeSubmissionRequest {

    @Min(value = 1, message = "contestId must be a positive integer")
    @Schema(description = "Codeforces contest ID", example = "2100")
    private int contestId;

    @NotBlank(message = "problemIndex must not be blank")
    @Size(max = 3, message = "problemIndex must be at most 3 characters (e.g. A, B, C1)")
    @Schema(description = "Problem letter", example = "C1")
    private String problemIndex;

    /**
     * Source code submitted to Codeforces.
     *
     * Upper size bound is enforced in the service (throws SourceTooLargeException → 413)
     * rather than here, so the client receives a proper 413 instead of a generic 400.
     */
    @NotBlank(message = "sourceCode must not be blank")
    @Schema(description = "Paste your source code here exactly as submitted to Codeforces — no escaping needed",
            example = "// paste your code here")
    private String sourceCode;

    @NotNull(message = "language must not be null (JAVA, CPP, PYTHON, OTHER)")
    @Schema(description = "Submission language", allowableValues = {"JAVA", "CPP", "PYTHON", "OTHER"})
    private Language language;

    @NotNull(message = "verdict must not be null " +
             "(WRONG_ANSWER, TIME_LIMIT, MEMORY_LIMIT, RUNTIME_ERROR, COMPILATION_ERROR, OTHER)")
    @Schema(description = "Verdict received on Codeforces",
            allowableValues = {"WRONG_ANSWER", "TIME_LIMIT", "MEMORY_LIMIT",
                               "RUNTIME_ERROR", "COMPILATION_ERROR", "OTHER"})
    private Verdict verdict;

    /**
     * The failing test input, if available. Optional — may be absent or null.
     * When provided, Claude can give a more targeted root-cause analysis.
     */
    @Size(max = 4096, message = "failingTest must not exceed 4096 characters")
    @Schema(description = "The failing test case input shown by Codeforces (optional). " +
                          "Paste it verbatim — improves diagnosis accuracy.",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String failingTest;
}
