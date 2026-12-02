package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 409 — the request conflicts with existing data (email taken, name taken). */
public class ConflictException extends PaperTrailException {
    public ConflictException(String message) {
        super(message, HttpStatus.CONFLICT);
    }
}
