package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 409 — byte-identical file already uploaded (SHA-256 match). */
public class DuplicateDocumentException extends PaperTrailException {
    public DuplicateDocumentException(String message) {
        super(message, HttpStatus.CONFLICT);
    }
}
