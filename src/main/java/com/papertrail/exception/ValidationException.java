package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 400 — the request body or parameters are invalid. */
public class ValidationException extends PaperTrailException {
    public ValidationException(String message) {
        super(message, HttpStatus.BAD_REQUEST);
    }
}
