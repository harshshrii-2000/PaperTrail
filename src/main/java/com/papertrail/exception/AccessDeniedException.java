package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 403 — the caller lacks the required permission or role. */
public class AccessDeniedException extends PaperTrailException {
    public AccessDeniedException(String message) {
        super(message, HttpStatus.FORBIDDEN);
    }
}
