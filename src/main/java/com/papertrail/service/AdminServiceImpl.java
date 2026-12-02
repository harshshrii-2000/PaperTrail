package com.papertrail.service;

import com.papertrail.dao.AuditLogDao;
import com.papertrail.dao.CategoryDao;
import com.papertrail.dao.DocumentDao;
import com.papertrail.dao.DocumentVersionDao;
import com.papertrail.dao.PermissionDao;
import com.papertrail.dao.SessionDao;
import com.papertrail.dao.UserDao;
import com.papertrail.dto.PublicUser;
import com.papertrail.entity.Category;
import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.exception.AccessDeniedException;
import com.papertrail.exception.ConflictException;
import com.papertrail.exception.ResourceNotFoundException;
import com.papertrail.exception.ValidationException;
import com.papertrail.util.EntityUtils;
import com.papertrail.util.FileUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Administration logic with the safety rails from the reference implementation:
 * an admin can never remove their own admin role, deactivate, or delete
 * themselves; the admin role must always keep {@code users:manage}; and the
 * shared permission matrix is read-only inside the demo workspace.
 */
@Service
public class AdminServiceImpl implements AdminService {

    private static final Pattern EMAIL_RE = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    private static final Set<String> ROLES = Set.of("admin", "employee", "auditor");

    /** Longest user display name stored (longer input is truncated, not rejected). */
    private static final int MAX_USER_NAME_LENGTH = 150;
    /** Longest category name stored. */
    private static final int MAX_CATEGORY_NAME_LENGTH = 100;
    /** Longest category description stored. */
    private static final int MAX_CATEGORY_DESCRIPTION_LENGTH = 255;

    private final UserDao userDao;
    private final PermissionDao permissionDao;
    private final CategoryDao categoryDao;
    private final DocumentDao documentDao;
    private final DocumentVersionDao versionDao;
    private final AuditLogDao auditLogDao;
    private final SessionDao sessionDao;
    private final AuditService auditService;
    private final int uploadMaxMb;
    private final String uploadAllowedTypes;
    private final long startNanos = System.nanoTime();

    public AdminServiceImpl(UserDao userDao, PermissionDao permissionDao, CategoryDao categoryDao,
                            DocumentDao documentDao, DocumentVersionDao versionDao,
                            AuditLogDao auditLogDao, SessionDao sessionDao, AuditService auditService,
                            @Value("${app.upload.max-mb:25}") int uploadMaxMb,
                            @Value("${app.upload.allowed-types:pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,md,png,jpg,jpeg}") String uploadAllowedTypes) {
        this.userDao = userDao;
        this.permissionDao = permissionDao;
        this.categoryDao = categoryDao;
        this.documentDao = documentDao;
        this.versionDao = versionDao;
        this.auditLogDao = auditLogDao;
        this.sessionDao = sessionDao;
        this.auditService = auditService;
        this.uploadMaxMb = uploadMaxMb;
        this.uploadAllowedTypes = uploadAllowedTypes;
    }

    @Override
    public List<PublicUser> listUsers(User admin) {
        return userDao.findAllByDemo(admin.isDemo()).stream()
                .map(this::toPublic).toList();
    }

    @Override
    public PublicUser createUser(User admin, String name, String email, String role, String ip) {
        boolean demo = admin.isDemo();
        if (name == null || name.trim().isEmpty()) {
            throw new ValidationException("Name is required.");
        }
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        if (!EMAIL_RE.matcher(cleanEmail).matches()) {
            throw new ValidationException("Enter a valid email address.");
        }
        if (!ROLES.contains(role)) {
            throw new ValidationException("Unknown role.");
        }
        if (userDao.findByEmail(cleanEmail).isPresent()) {
            throw new ConflictException("That email is already registered.");
        }
        long id = userDao.insert(name.trim().substring(0, Math.min(name.trim().length(), MAX_USER_NAME_LENGTH)),
                cleanEmail, role, demo, EntityUtils.nowIso());
        User u = EntityUtils.requireFound(userDao.findById(id), "User not found.");
        auditService.log(admin, "USER_CREATED", "USER", id,
                "{\"email\":" + quote(cleanEmail) + ",\"role\":" + quote(role) + "}", ip, demo);
        return toPublic(u);
    }

    @Override
    public PublicUser updateUser(User admin, long id, String role, Boolean active, String ip) {
        boolean demo = admin.isDemo();
        User u = EntityUtils.requireFound(userDao.findByIdAndDemo(id, demo), "User not found.");
        // RULE: an admin can never remove their own admin role (or deactivate themselves).
        if (u.getId().equals(admin.getId())) {
            if (role != null && !"admin".equals(role)) {
                throw new ValidationException("You cannot remove your own administrator role.");
            }
            if (Boolean.FALSE.equals(active)) {
                throw new ValidationException("You cannot deactivate your own account.");
            }
        }
        if (role != null) {
            if (!ROLES.contains(role)) throw new ValidationException("Unknown role.");
            userDao.updateRole(u.getId(), role);
        }
        if (active != null) {
            userDao.updateActive(u.getId(), active);
            if (!active) sessionDao.deleteByUserId(u.getId());
        }
        User upd = EntityUtils.requireFound(userDao.findById(u.getId()), "User not found.");
        auditService.log(admin, "USER_UPDATED", "USER", u.getId(),
                "{\"role\":" + quote(upd.getRole()) + ",\"active\":" + upd.isActive() + "}", ip, demo);
        return toPublic(upd);
    }

    @Override
    public void deleteUser(User admin, long id, String ip) {
        boolean demo = admin.isDemo();
        User u = EntityUtils.requireFound(userDao.findByIdAndDemo(id, demo), "User not found.");
        if (u.getId().equals(admin.getId())) {
            throw new ValidationException("You cannot delete your own account.");
        }
        userDao.deleteById(u.getId());
        auditService.log(admin, "USER_DELETED", "USER", u.getId(),
                "{\"email\":" + quote(u.getEmail()) + "}", ip, demo);
    }

    @Override
    public Map<String, Object> roleMatrix(User admin) {
        List<Map<String, Object>> roles = List.of("admin", "employee", "auditor").stream()
                .map(r -> Map.<String, Object>of("role", r,
                        "permissions", sorted(permissionDao.permissionsForRole(r))))
                .toList();
        List<Map<String, String>> perms = permissionDao.all().stream()
                .map(p -> Map.of("code", p.code(), "description", p.description()))
                .toList();
        return Map.of("roles", roles, "permissions", perms);
    }

    @Override
    @Transactional
    public java.util.List<String> updateRolePermissions(User admin, String role, List<String> permissions, String ip) {
        if (!ROLES.contains(role)) {
            throw new ResourceNotFoundException("Unknown role.");
        }
        // Demo isolation: the permission matrix is shared config — read-only in demo.
        if (admin.isDemo()) {
            throw new AccessDeniedException("Permission changes are disabled in the demo workspace.");
        }
        if (permissions == null) {
            throw new ValidationException("permissions must be an array of codes.");
        }
        Set<String> known = PermissionDao.knownCodes();
        for (String p : permissions) {
            if (!known.contains(p)) {
                throw new ValidationException("Unknown permission: " + p);
            }
        }
        // Guard: the admin role must keep users:manage.
        if ("admin".equals(role) && !permissions.contains(Permission.USERS_MANAGE.code())) {
            throw new ValidationException(
                    "The admin role must keep users:manage — otherwise nobody could administer the system.");
        }
        Set<String> deduped = new TreeSet<>(permissions);
        permissionDao.replaceRolePermissions(role, deduped);
        // (returns the sorted list below)
        auditService.log(admin, "ROLE_UPDATED", "ROLE", null,
                "{\"role\":" + quote(role) + "}", ip, admin.isDemo());
        return sorted(permissionDao.permissionsForRole(role));
    }

    @Override
    public List<Category> listCategories(User admin) {
        return categoryDao.findAllByDemo(admin.isDemo());
    }

    @Override
    public Category createCategory(User admin, String name, String description, String ip) {
        boolean demo = admin.isDemo();
        if (name == null || name.trim().isEmpty()) {
            throw new ValidationException("Name is required.");
        }
        String clean = name.trim();
        if (categoryDao.findByNameAndDemo(clean, demo).isPresent()) {
            throw new ConflictException("That category already exists.");
        }
        long id = categoryDao.insert(clean.substring(0, Math.min(clean.length(), MAX_CATEGORY_NAME_LENGTH)),
                description == null ? "" : description.substring(0, Math.min(description.length(), MAX_CATEGORY_DESCRIPTION_LENGTH)),
                demo);
        Category c = EntityUtils.requireFound(categoryDao.findById(id), "Category not found.");
        auditService.log(admin, "CATEGORY_CREATED", "CATEGORY", id,
                "{\"name\":" + quote(clean) + "}", ip, demo);
        return c;
    }

    @Override
    public Category updateCategory(User admin, long id, String name, String description, String ip) {
        boolean demo = admin.isDemo();
        Category c = EntityUtils.requireFound(categoryDao.findByIdAndDemo(id, demo),
                "Category not found.");
        if (name != null && name.trim().isEmpty()) {
            throw new ValidationException("Name is required.");
        }
        categoryDao.update(c.getId(),
                name == null ? null : name.trim().substring(0, Math.min(name.trim().length(), MAX_CATEGORY_NAME_LENGTH)),
                description == null ? null : description.substring(0, Math.min(description.length(), MAX_CATEGORY_DESCRIPTION_LENGTH)));
        auditService.log(admin, "CATEGORY_UPDATED", "CATEGORY", c.getId(), "{}", ip, demo);
        return EntityUtils.requireFound(categoryDao.findById(c.getId()), "Category not found.");
    }

    @Override
    public void deleteCategory(User admin, long id, String ip) {
        boolean demo = admin.isDemo();
        Category c = EntityUtils.requireFound(categoryDao.findByIdAndDemo(id, demo),
                "Category not found.");
        categoryDao.unassignFromDocuments(c.getId());
        categoryDao.deleteById(c.getId());
        auditService.log(admin, "CATEGORY_DELETED", "CATEGORY", c.getId(),
                "{\"name\":" + quote(c.getName()) + "}", ip, demo);
    }

    @Override
    public Map<String, Object> systemHealth(User admin) {
        boolean demo = admin.isDemo();
        long t0 = System.currentTimeMillis();
        boolean dbOk;
        try {
            userDao.count();
            dbOk = true;
        } catch (Exception e) {
            dbOk = false;
        }
        long latency = System.currentTimeMillis() - t0;
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("users", userDao.countByDemo(demo));
        counts.put("documents", documentDao.countActiveByDemo(demo));
        counts.put("versions", versionDao.countByDemo(demo));
        counts.put("audit_events", auditLogDao.countByDemo(demo));
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("upload_max_mb", uploadMaxMb);
        config.put("upload_allowed_types", List.of(uploadAllowedTypes.split(",")));
        config.put("resend_configured", System.getenv("RESEND_API_KEY") != null
                && !System.getenv("RESEND_API_KEY").isBlank());
        config.put("demo_workspace", demo);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", dbOk);
        out.put("uptime_seconds", (System.nanoTime() - startNanos) / 1_000_000_000L);
        out.put("db_latency_ms", latency);
        out.put("storage_bytes", FileUtil.dirSize(Paths.get("./data/uploads")));
        out.put("counts", counts);
        out.put("config", config);
        return out;
    }

    private PublicUser toPublic(User u) {
        return new PublicUser(u.getId(), u.getName(), u.getEmail(), u.getRole(),
                u.isActive(), null, null);
    }

    private static List<String> sorted(Set<String> s) {
        return s.stream().sorted().collect(Collectors.toList());
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
