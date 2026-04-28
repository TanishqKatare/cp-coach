package com.cpcoach.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * Minimal envelope for any CF API call where we only care about the
 * {@code status} field — currently used by user.info during handle verification.
 *
 * CF response shape:
 *   { "status": "OK", "result": [...] }            ← handle exists
 *   { "status": "FAILED", "comment": "..." }       ← handle not found
 *
 * The result/comment fields are ignored — caller only inspects status.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class CfStatusResponse {
    private String status;
}
