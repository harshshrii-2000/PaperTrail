package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 404 — the requested row does not exist (or not in this workspace). */
public class ResourceNotFoundException extends PaperTrailException {
    public ResourceNotFoundException(String message) {
        super(message, HttpStatus.NOT_FOUND);
    }
}
