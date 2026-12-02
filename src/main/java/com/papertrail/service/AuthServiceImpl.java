package com.papertrail.service;

import com.papertrail.dao.PermissionDao;
import com.papertrail.dao.SessionDao;
import com.papertrail.dao.UserDao;
import com.papertrail.entity.Session;
import com.papertrail.entity.User;
import com.papertrail.exception.AccessDeniedException;
import com.papertrail.exception.PaperTrailException;
import com.papertrail.util.EntityUtils;
import com.papertrail.util.HashUtil;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Session + RBAC implementation.
 *
 * <p>Sessions are opaque random tokens stored server-side and carried in the
 * httpOnly {@code pt_session} cookie (7-day TTL, single active session per
 * user). Every protected endpoint resolves the user here; permission checks
 * read the role matrix live from the database, so admin edits take effect
 * without a restart. UI buttons are never treated as security.
 */
@Service
public class AuthServiceImpl implements AuthService {

    private static final String COOKIE_NAME = "pt_session";
    /** Session lifetime in days (single active session per user). */
    private static final int SESSION_TTL_DAYS = 7;
    /** Authorization header prefix for bearer tokens (case-insensitive). */
    private static final String BEARER_PREFIX = "bearer ";

    private final SessionDao sessionDao;
    private final UserDao userDao;
    private final PermissionDao permissionDao;
    private final AuditService auditService;

    public AuthServiceImpl(SessionDao sessionDao, UserDao userDao,
                           PermissionDao permissionDao, AuditService auditService) {
        this.sessionDao = sessionDao;
        this.userDao = userDao;
        this.permissionDao = permissionDao;
        this.auditService = auditService;
    }

    @Override
    public User currentUser(HttpServletRequest request) {
        String token = sessionToken(request);
        if (token == null || token.isBlank()) return null;
        Session s = sessionDao.findByToken(token).orElse(null);
        if (s == null) return null;
        // Expired tokens are deleted on sight.
        if (Instant.parse(s.getExpiresAt()).isBefore(Instant.now())) {
            sessionDao.deleteByToken(token);
            return null;
        }
        User u = userDao.findById(s.getUserId()).orElse(null);
        if (u == null || !u.isActive()) return null;
        return u;
    }

    @Override
    public User requireUser(HttpServletRequest request) {
        User u = currentUser(request);
        if (u == null) {
            throw new PaperTrailException(
                    "Your session has expired. Please sign in again.", HttpStatus.UNAUTHORIZED);
        }
        return u;
    }

    @Override
    public User requirePermission(HttpServletRequest request, String permission) {
        User u = requireUser(request);
        if (!permissionDao.permissionsForRole(u.getRole()).contains(permission)) {
            auditService.log(u, "ACCESS_DENIED", "PERMISSION", null,
                    "{\"permission\":" + quote(permission)
                            + ",\"path\":" + quote(request.getRequestURI()) + "}",
                    clientIp(request), u.isDemo());
            throw new AccessDeniedException("You do not have permission to perform this action.");
        }
        return u;
    }

    @Override
    public boolean isDemoWorkspace(User user) {
        return user.isDemo();
    }

    @Override
    public String createSession(User user) {
        String token = HashUtil.newToken();
        String expires = Instant.now().plus(SESSION_TTL_DAYS, ChronoUnit.DAYS)
                .truncatedTo(ChronoUnit.SECONDS).toString();
        // Single active session per user: revoke the old one first.
        sessionDao.deleteByUserId(user.getId());
        sessionDao.insert(user.getId(), token, expires, EntityUtils.nowIso());
        return token;
    }

    @Override
    @Transactional // user insert + session writes commit atomically
    public OtpSignIn completeOtpSignIn(String email) {
        User user = userDao.findByEmail(email).filter(u -> !u.isDemo()).orElse(null);
        boolean isNew = false;
        if (user == null) {
            String base = email.split("@")[0].replaceAll("[._-]+", " ").trim();
            String name = base.isEmpty() ? "PaperTrail User"
                    : java.util.Arrays.stream(base.split("\\s+"))
                            .map(w -> w.substring(0, 1).toUpperCase() + w.substring(1))
                            .reduce((a, b) -> a + " " + b).orElse("PaperTrail User");
            long id = userDao.insert(name, email, "employee", false, EntityUtils.nowIso());
            user = EntityUtils.requireFound(userDao.findById(id), "User not found.");
            isNew = true;
        }
        if (!user.isActive()) {
            throw new com.papertrail.exception.AccessDeniedException(
                    "This account has been deactivated. Contact an administrator.");
        }
        String token = createSession(user);
        return new OtpSignIn(user, token, isNew);
    }

    @Override
    public void logout(HttpServletRequest request) {
        String token = sessionToken(request);
        if (token != null && !token.isBlank()) {
            sessionDao.deleteByToken(token);
        }
    }

    @Override
    public String clientIp(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "" : request.getRemoteAddr();
    }

    /** Read the token from the cookie first, then the Authorization header. */
    private String sessionToken(HttpServletRequest request) {
        if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if (COOKIE_NAME.equals(c.getName())) {
                    return c.getValue();
                }
            }
        }
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.toLowerCase().startsWith(BEARER_PREFIX)) {
            return auth.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
