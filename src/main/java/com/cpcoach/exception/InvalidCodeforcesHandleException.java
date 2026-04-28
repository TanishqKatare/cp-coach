package com.cpcoach.exception;

/**
 * 400 — the CF API confirmed this handle does not exist on Codeforces.
 * Distinct from CodeforcesApiException (which is for CF being unreachable).
 */
public class InvalidCodeforcesHandleException extends RuntimeException {
    public InvalidCodeforcesHandleException(String handle) {
        super("Codeforces handle '" + handle + "' does not exist");
    }
}
