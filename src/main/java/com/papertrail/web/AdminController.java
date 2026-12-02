package com.papertrail.web;

import com.papertrail.dto.ApiResponse;
import com.papertrail.dto.PublicUser;
import com.papertrail.dto.Requests;
import com.papertrail.entity.Category;
import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.service.AdminService;
import com.papertrail.service.AuthService;
import com.papertrail.service.EmailService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * {@code /api/admin} — user management, role/permission matrix, categories,
 * system health. All endpoints require {@code users:manage} / the matching
 * permission; everything is workspace-scoped.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AuthService auth;
    private final AdminService admin;
    private final EmailService emailService;
    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(AdminController.class);

    public AdminController(AuthService auth, AdminService admin, EmailService emailService) {
        this.auth = auth;
        this.admin = admin;
        this.emailService = emailService;
    }

    /** GET /api/admin/users — users of the caller's workspace. */
    @GetMapping("/users")
    public Map<String, List<PublicUser>> users(HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.USERS_MANAGE.code());
        return Map.of("users", admin.listUsers(me));
    }

    /** POST /api/admin/users — create a user (email must be unique), then email them an invitation. */
    @PostMapping("/users")
    public ResponseEntity<Map<String, Object>> createUser(@RequestBody Requests.UserCreateRequest body,
                                                          HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.USERS_MANAGE.code());
        PublicUser created = admin.createUser(me, body.name(), body.email(), body.role(),
                auth.clientIp(req));
        // Best-effort: the account exists either way; the invite email just
        // informs the new member. A send failure must never roll back creation.
        boolean emailSent = sendInviteEmail(created, me);
        return ResponseEntity.status(201)
                .body(Map.of("user", created, "email_sent", emailSent));
    }

    /** Send the "you've been invited" email; returns false instead of throwing. */
    private boolean sendInviteEmail(PublicUser created, User inviter) {
        // True only when a real mail provider (Resend) accepted the send —
        // the console fallback prints + throws, so it never reports success.
        boolean realMail = emailService.isConfigured();
        try {
            String text = "Hi " + created.name() + " — " + inviter.getName()
                    + " has invited you to join PaperTrail as " + created.role() + ". "
                    + "Open the PaperTrail web app and sign in with this email address ("
                    + created.email() + "); we'll email you a one-time code each time you sign in. "
                    + "No password to remember.";
            emailService.send(created.email(),
                    "You've been invited to PaperTrail",
                    com.papertrail.service.ResendEmailProvider.inviteEmailHtml(
                            created.name(), created.email(), created.role(), inviter.getName()),
                    text);
            return realMail;
        } catch (Exception e) {
            // A provider rejection (e.g. Resend test mode, unverified sender)
            // must never roll back the created account — just report it.
            log.warn("[invite] invite email to {} not delivered: {}", created.email(), e.getMessage());
            return false;
        }
    }

    /** PATCH /api/admin/users/{id} — change role and/or active flag. */
    @PatchMapping("/users/{id}")
    public PublicUser updateUser(@PathVariable long id,
                                 @RequestBody Requests.UserPatchRequest body,
                                 HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.USERS_MANAGE.code());
        return admin.updateUser(me, id, body == null ? null : body.role(),
                body == null ? null : body.active(), auth.clientIp(req));
    }

    /** DELETE /api/admin/users/{id} — hard delete. */
    @DeleteMapping("/users/{id}")
    public ApiResponse<?> deleteUser(@PathVariable long id, HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.USERS_MANAGE.code());
        admin.deleteUser(me, id, auth.clientIp(req));
        return ApiResponse.success();
    }

    /** GET /api/admin/roles — the 13-permission matrix per role. */
    @GetMapping("/roles")
    public Map<String, Object> roles(HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.ROLES_MANAGE.code());
        return admin.roleMatrix(me);
    }

    /**
     * PATCH /api/admin/roles/{role} — replace the role's permission set
     * (deduped; the admin role must keep users:manage).
     */
    @PatchMapping("/roles/{role}")
    public Map<String, Object> updateRole(@PathVariable String role,
                                          @RequestBody Requests.RolePermissionsRequest body,
                                          HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.ROLES_MANAGE.code());
        return Map.of("role", role, "permissions",
                admin.updateRolePermissions(me, role,
                        body == null ? null : body.permissions(), auth.clientIp(req)));
    }

    /** GET /api/admin/categories — workspace categories (usage counts). */
    /**
     * GET /api/admin/categories — any signed-in user (the upload form needs it).
     */
    @GetMapping("/categories")
    public Map<String, List<Category>> categories(HttpServletRequest req) {
        User me = auth.requireUser(req);
        return Map.of("categories", admin.listCategories(me));
    }

    /** POST /api/admin/categories — create a category. */
    @PostMapping("/categories")
    public ResponseEntity<Category> createCategory(@RequestBody Requests.CategoryRequest body,
                                                   HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.CATEGORIES_MANAGE.code());
        return ResponseEntity.status(201)
                .body(admin.createCategory(me, body.name(), body.description(),
                        auth.clientIp(req)));
    }

    /** PATCH /api/admin/categories/{id} — rename / re-describe. */
    @PatchMapping("/categories/{id}")
    public Category updateCategory(@PathVariable long id,
                                   @RequestBody Requests.CategoryRequest body,
                                   HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.CATEGORIES_MANAGE.code());
        return admin.updateCategory(me, id, body == null ? null : body.name(),
                body == null ? null : body.description(), auth.clientIp(req));
    }

    /** DELETE /api/admin/categories/{id} — documents keep working, category=null. */
    @DeleteMapping("/categories/{id}")
    public ApiResponse<?> deleteCategory(@PathVariable long id, HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.CATEGORIES_MANAGE.code());
        admin.deleteCategory(me, id, auth.clientIp(req));
        return ApiResponse.success();
    }

    /** GET /api/admin/system — DB health, storage, counts, config snapshot. */
    @GetMapping("/system")
    public Map<String, Object> system(HttpServletRequest req) {
        User me = auth.requirePermission(req, Permission.SYSTEM_MANAGE.code());
        return admin.systemHealth(me);
    }
}
