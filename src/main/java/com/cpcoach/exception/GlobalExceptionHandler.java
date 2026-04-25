package com.cpcoach.exception;

import com.cpcoach.dto.ErrorDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 404 — contest or problem index not found on Codeforces */
    @ExceptionHandler(ProblemNotFoundException.class)
    public ResponseEntity<ErrorDto> handleProblemNotFound(ProblemNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "Problem Not Found", ex.getMessage());
    }

    /** 502 — Claude API call failed or returned unexpected content */
    @ExceptionHandler(AnthropicApiException.class)
    public ResponseEntity<ErrorDto> handleAnthropicError(AnthropicApiException ex) {
        return build(HttpStatus.BAD_GATEWAY, "Hint Generation Failed", ex.getMessage());
    }

    /** 400 — bad level number or other validation failure */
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
                        ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown"));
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
}
