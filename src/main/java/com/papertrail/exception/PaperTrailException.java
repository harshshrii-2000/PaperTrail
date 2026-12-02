package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/**
 * Root of the PaperTrail exception hierarchy (inheritance).
 *
 * <p>Every domain error extends this class and carries the HTTP status the
 * client should see. {@link GlobalExceptionHandler} translates each subtype
 * into a JSON {@code {"error": "..."}} response — the frontend never sees a
 * stack trace.
 */
public class PaperTrailException extends RuntimeException {

    private final HttpStatus status;

    public PaperTrailException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public PaperTrailException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /** The HTTP status this error maps to. */
    public HttpStatus getStatus() {
        return status;
    }
}
