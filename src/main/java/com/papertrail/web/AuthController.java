package com.papertrail.web;

import com.papertrail.dao.UserDao;
import com.papertrail.dto.ApiResponse;
import com.papertrail.dto.PublicUser;
import com.papertrail.dto.Requests;
import com.papertrail.entity.User;
import com.papertrail.exception.ValidationException;
import com.papertrail.service.AuditService;
import com.papertrail.service.AuthService;
import com.papertrail.service.OtpService;
import com.papertrail.util.EntityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code /api/auth} — OTP request/verify, demo login, logout, me.
 *
 * <p>Sign-in is session-based: an opaque token in the httpOnly
 * {@code pt_session} cookie (7-day TTL). New emails auto-create an employee
 * account on first verified sign-in.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Set<String> DEMO_ROLES = Set.of("admin", "employee", "auditor");

    private final OtpService otpService;
    private final AuthService authService;
    private final AuditService auditService;
    private final UserDao userDao;
    private final com.papertrail.dao.PermissionDao permissionDao;

    public AuthController(OtpService otpService, AuthService authService,
                          AuditService auditService, UserDao userDao,
                          com.papertrail.dao.PermissionDao permissionDao) {
        this.otpService = otpService;
        this.authService = authService;
        this.auditService = auditService;
        this.userDao = userDao;
        this.permissionDao = permissionDao;
    }

    /**
     * POST /api/auth/request-code — public.
     * Validate, rate-limit (429 beyond 5/10min/IP), store the hashed challenge,
     * then email the code. Success is returned ONLY after provider acceptance.
     */
    @PostMapping("/request-code")
    public ApiResponse<?> requestCode(@RequestBody(required = false) Requests.OtpRequest body,
                                      HttpServletRequest req) {
        String email = body == null || body.email() == null
                ? "" : body.email().trim().toLowerCase();
        String ip = authService.clientIp(req);
        if (otpService.isRateLimited(ip)) {
            throw new com.papertrail.exception.PaperTrailException(
                    "Too many requests — please wait a few minutes and try again.",
                    HttpStatus.TOO_MANY_REQUESTS);
        }
        return otpService.requestCode(email);
    }

    /**
     * POST /api/auth/verify-code — public.
     * Timing-safe code check (5 attempts max), then sign-in: auto-create the
     * account on first sign-in (role employee), mint the session cookie.
     */
    @PostMapping("/verify-code")
    public Map<String, Object> verifyCode(@RequestBody(required = false) Requests.VerifyRequest body,
                                          HttpServletRequest req, HttpServletResponse res) {
        String email = body == null || body.email() == null
                ? "" : body.email().trim().toLowerCase();
        String code = body == null || body.code() == null ? "" : body.code().trim();
        otpService.verifyCode(email, code);

        // Transactional: find-or-create the account and mint the session
        // atomically (see AuthServiceImpl.completeOtpSignIn).
        AuthService.OtpSignIn signIn = authService.completeOtpSignIn(email);
        User user = signIn.user();
        setSessionCookie(res, signIn.token());
        String ip = authService.clientIp(req);
        auditService.log(user, signIn.isNew() ? "USER_CREATED" : "USER_SIGNED_IN", "USER", user.getId(),
                "{\"via\":\"otp\"}", ip, false);
        // The SPA also stores the token for fetch() calls (Bearer fallback).
        return Map.of("ok", true, "token", signIn.token(), "user", toPublic(user),
                "isNew", signIn.isNew());
    }

    /**
     * POST /api/auth/demo-login — public.
     * One-click sign-in as a seeded demo user. The session is flagged demo, so
     * every later query is scoped to the strictly isolated demo workspace.
     */
    @PostMapping("/demo-login")
    public Map<String, Object> demoLogin(@RequestBody(required = false) Requests.DemoLoginRequest body,
                                         HttpServletRequest req, HttpServletResponse res) {
        String role = body == null || body.role() == null ? "" : body.role().toLowerCase();
        if (!DEMO_ROLES.contains(role)) {
            throw new ValidationException("Pick a demo role: admin, employee, or auditor.");
        }
        User user = userDao.findByRoleAndDemoNamed(role, true).stream().findFirst()
                .orElseThrow(() -> new com.papertrail.exception.PaperTrailException(
                        "Demo users are missing — restart the server to reseed.",
                        HttpStatus.INTERNAL_SERVER_ERROR));
        String token = authService.createSession(user);
        setSessionCookie(res, token);
        auditService.log(user, "USER_SIGNED_IN", "USER", user.getId(),
                "{\"via\":\"demo\"}", authService.clientIp(req), true);
        return Map.of("ok", true, "token", token, "user", toPublic(user));
    }

    /** POST /api/auth/logout — revoke the session server-side, clear cookie. */
    @PostMapping("/logout")
    public ApiResponse<?> logout(HttpServletRequest req, HttpServletResponse res) {
        authService.requireUser(req);
        authService.logout(req);
        clearSessionCookie(res);
        return ApiResponse.success();
    }

    /**
     * GET /api/auth/me — the caller's public profile + effective permissions
     * + workspace flag; the SPA uses this to render the role-gated UI.
     */
    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest req) {
        User u = authService.requireUser(req);
        List<String> perms = permissionDao.permissionsForRole(u.getRole()).stream()
                .sorted().toList();
        return Map.of("user", new PublicUser(u.getId(), u.getName(), u.getEmail(),
                u.getRole(), u.isActive(), perms, u.isDemo()));
    }

    /** Public profile: no hashes, tokens, or internal flags. */
    static PublicUser toPublic(User u) {
        return new PublicUser(u.getId(), u.getName(), u.getEmail(), u.getRole(),
                u.isActive(), null, null);
    }

    private static void setSessionCookie(HttpServletResponse res, String token) {
        res.addHeader("Set-Cookie", ResponseCookie.from("pt_session", token)
                .httpOnly(true).path("/").maxAge(Duration.ofDays(7))
                .sameSite("Lax").build().toString());
    }

    private static void clearSessionCookie(HttpServletResponse res) {
        res.addHeader("Set-Cookie", ResponseCookie.from("pt_session", "")
                .httpOnly(true).path("/").maxAge(0).sameSite("Lax").build().toString());
    }
}
