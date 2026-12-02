package com.papertrail.service;

import com.papertrail.entity.User;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Sessions and server-side access control (interface).
 */
public interface AuthService {

    /**
     * Resolve the signed-in user from the request (cookie or Bearer token).
     *
     * @param request the HTTP request
     * @return the user, or null when signed out
     */
    User currentUser(HttpServletRequest request);

    /**
     * Require a signed-in user.
     *
     * @throws com.papertrail.exception.PaperTrailException 401 when signed out
     */
    User requireUser(HttpServletRequest request);

    /**
     * Require one permission (server-side RBAC). Denials are audit-logged.
     *
     * @return the signed-in user
     * @throws com.papertrail.exception.AccessDeniedException 403 when lacking it
     */
    User requirePermission(HttpServletRequest request, String permission);

    /**
     * Workspace flag for the caller: true = demo workspace, false = real.
     */
    boolean isDemoWorkspace(User user);

    /**
     * Create a fresh session for a user (revokes any previous session first).
     *
     * @return the new token
     */
    String createSession(User user);

    /**
     * Complete an OTP sign-in: find-or-create the (real-workspace) user by
     * email and mint a session for them.
     *
     * <p>Transactional: the user insert (first sign-in) and the session
     * writes commit atomically, so a crash can never leave an account without
     * a session or vice versa.
     *
     * @return the sign-in outcome (user, token, whether the account is new)
     */
    OtpSignIn completeOtpSignIn(String email);

    /** Revoke the caller's session. */
    void logout(HttpServletRequest request);

    /** Best-effort client IP for audit records. */
    String clientIp(HttpServletRequest request);

    /** Outcome of {@link #completeOtpSignIn(String)}. */
    record OtpSignIn(User user, String token, boolean isNew) {
    }
}
