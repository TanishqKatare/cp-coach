package com.cpcoach.exception;

import com.cpcoach.model.Language;

public class UnsupportedLanguageException extends RuntimeException {

    public UnsupportedLanguageException(Language language) {
        super("Language %s is not currently supported for submission analysis".formatted(language));
    }
}
