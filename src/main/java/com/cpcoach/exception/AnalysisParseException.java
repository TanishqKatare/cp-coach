package com.cpcoach.exception;

public class AnalysisParseException extends RuntimeException {

    public AnalysisParseException(String message) {
        super(message);
    }

    public AnalysisParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
