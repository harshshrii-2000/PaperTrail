package com.papertrail.exception;

import org.springframework.http.HttpStatus;

/** 503 — RESEND_API_KEY is not set, so OTP emails cannot be sent. */
public class EmailNotConfiguredException extends PaperTrailException {
    public EmailNotConfiguredException(String message) {
        super(message, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
