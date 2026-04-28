package com.cpcoach.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CfHandleRequest {

    @NotBlank(message = "codeforcesHandle must not be blank")
    @Size(min = 3, max = 24, message = "codeforcesHandle must be 3–24 characters")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$",
             message = "codeforcesHandle may only contain letters, digits, and underscore")
    @Schema(description = "Codeforces handle to link to this account. Verified against the CF API.",
            example = "tourist")
    private String codeforcesHandle;
}
