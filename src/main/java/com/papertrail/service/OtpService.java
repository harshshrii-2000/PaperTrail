package com.papertrail.service;

import com.papertrail.dto.ApiResponse;

/**
 * One-time-password challenges (interface — injected by interface).
 */
public interface OtpService {

    /**
     * Start a challenge for an email: validate, rate-limit, store the hashed
     * code, and email it. The success response is returned ONLY after the
     * provider accepts the email.
     *
     * @param email the address (already normalized)
     * @return response envelope; callers map it to HTTP
     */
    ApiResponse<?> requestCode(String email);

    /**
     * Verify a submitted code.
     *
     * @param email the address (already normalized)
     * @param code  the 6-digit code
     * @return the email when valid (caller then signs the user in)
     * @throws com.papertrail.exception.ValidationException on any failure
     */
    String verifyCode(String email, String code);

    /**
     * True when the caller IP is over the 5-requests-per-10-minutes budget.
     * The controller checks this before creating a challenge.
     */
    boolean isRateLimited(String ip);
}
