package com.cpcoach.exception;

/**
 * 502 — CF itself is unreachable or returned an unexpected response.
 * Distinct from InvalidCodeforcesHandleException (handle not found → 400).
 */
public class CodeforcesApiException extends RuntimeException {
    public CodeforcesApiException(String message) {
        super(message);
    }
    public CodeforcesApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
