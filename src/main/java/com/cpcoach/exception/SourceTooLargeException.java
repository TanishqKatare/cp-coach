package com.cpcoach.exception;

public class SourceTooLargeException extends RuntimeException {

    private static final int LIMIT_KB = 10;

    public SourceTooLargeException(int actualBytes) {
        super("Source code is %d bytes — exceeds the %d KB limit (%d bytes)"
                .formatted(actualBytes, LIMIT_KB, LIMIT_KB * 1024));
    }
}
