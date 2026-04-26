package com.cpcoach.exception;

import com.cpcoach.dto.ErrorDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // -------------------------------------------------------------------------
    // Weekend 1 handlers
    // -------------------------------------------------------------------------

    /** 404 — contest or problem index not found on Codeforces */
    @ExceptionHandler(ProblemNotFoundException.class)
    public ResponseEntity<ErrorDto> handleProblemNotFound(ProblemNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "Problem Not Found", ex.getMessage());
    }

    /** 502 — Claude API call failed or returned no content */
    @ExceptionHandler(AnthropicApiException.class)
    public ResponseEntity<ErrorDto> handleAnthropicError(AnthropicApiException ex) {
        return build(HttpStatus.BAD_GATEWAY, "Claude API Error", ex.getMessage());
    }

    /** 400 — bad level number or other programmatic validation */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorDto> handleBadArgument(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
    }

    /** 400 — missing required query parameter */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorDto> handleMissingParam(MissingServletRequestParameterException ex) {
        return build(HttpStatus.BAD_REQUEST, "Missing Parameter",
                "Required parameter '%s' is missing".formatted(ex.getParameterName()));
    }

    /** 400 — query parameter has wrong type (e.g. letters instead of int for contestId) */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorDto> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(HttpStatus.BAD_REQUEST, "Invalid Parameter",
                "Parameter '%s' must be of type %s".formatted(
                        ex.getName(),
                        ex.getRequiredType() != null
                                ? ex.getRequiredType().getSimpleName() : "unknown"));
    }

    // -------------------------------------------------------------------------
    // Weekend 2 handlers
    // -------------------------------------------------------------------------

    /**
     * 400 — Bean Validation failure on a @RequestBody field.
     * Collects all field errors into a single readable message.
     * e.g. "problemIndex: must not be blank; verdict: must not be null"
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorDto> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, "Validation Failed", message);
    }

    /**
     * 400 — Malformed JSON body or unrecognised enum value.
     * Fires when Jackson can't deserialise the request (e.g. language: "KOTLIN"
     * when Language enum only has JAVA, CPP, PYTHON, OTHER).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorDto> handleUnreadable(HttpMessageNotReadableException ex) {
        String raw = ex.getMessage();
        // Extract the useful part — Jackson messages are verbose
        String message = (raw != null && raw.contains("Cannot deserialize"))
                ? "Invalid value in request body: " + extractJsonPath(raw)
                : "Request body is missing or not valid JSON";
        return build(HttpStatus.BAD_REQUEST, "Bad Request Body", message);
    }

    /** 413 — source code exceeds the 10 KB limit */
    @ExceptionHandler(SourceTooLargeException.class)
    public ResponseEntity<ErrorDto> handleSourceTooLarge(SourceTooLargeException ex) {
        return build(HttpStatus.PAYLOAD_TOO_LARGE, "Source Too Large", ex.getMessage());
    }

    /** 502 — Claude returned JSON we couldn't parse */
    @ExceptionHandler(AnalysisParseException.class)
    public ResponseEntity<ErrorDto> handleAnalysisParse(AnalysisParseException ex) {
        return build(HttpStatus.BAD_GATEWAY, "Analysis Parse Failed", ex.getMessage());
    }

    /** 400 — language not supported for analysis */
    @ExceptionHandler(UnsupportedLanguageException.class)
    public ResponseEntity<ErrorDto> handleUnsupportedLanguage(UnsupportedLanguageException ex) {
        return build(HttpStatus.BAD_REQUEST, "Unsupported Language", ex.getMessage());
    }

    /** 500 — catch-all for anything unexpected */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorDto> handleGeneric(Exception ex) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error",
                "An unexpected error occurred. Please try again.");
    }

    // -------------------------------------------------------------------------

    private static ResponseEntity<ErrorDto> build(HttpStatus status, String error, String message) {
        return ResponseEntity.status(status).body(
                ErrorDto.builder()
                        .status(status.value())
                        .error(error)
                        .message(message)
                        .timestamp(LocalDateTime.now())
                        .build()
        );
    }

    /** Pull the JSON path out of a Jackson deserialisation error message. */
    private static String extractJsonPath(String jacksonMessage) {
        int start = jacksonMessage.indexOf("[\"");
        int end   = jacksonMessage.indexOf("\"]", start);
        if (start >= 0 && end > start) {
            return jacksonMessage.substring(start + 2, end);
        }
        // fallback — first 120 chars is enough to see the field name
        return jacksonMessage.length() > 120
                ? jacksonMessage.substring(0, 120) + "…"
                : jacksonMessage;
    }
}
