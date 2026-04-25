package com.cpcoach.exception;

public class ProblemNotFoundException extends RuntimeException {

    public ProblemNotFoundException(int contestId, String problemIndex) {
        super("Problem not found: contestId=%d, index=%s".formatted(contestId, problemIndex));
    }
}
