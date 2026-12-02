package com.papertrail.dao;

import com.papertrail.enums.Permission;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * JDBC data access for the permission catalog ({@code permissions}) and the
 * role matrix ({@code role_permissions}).
 */
@Repository
public class PermissionDao {

    private final JdbcTemplate jdbc;

    public PermissionDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** All permission codes in the catalog, ordered. */
    public List<String> allCodes() {
        return jdbc.queryForList("SELECT code FROM permissions ORDER BY code", String.class);
    }

    /** All permissions with descriptions (for the admin matrix UI). */
    public List<PermissionRow> all() {
        return jdbc.query("SELECT code, description FROM permissions ORDER BY code",
                (rs, n) -> new PermissionRow(rs.getString("code"), rs.getString("description")));
    }

    /** Effective permission codes granted to a role (read live — no caching). */
    public Set<String> permissionsForRole(String role) {
        return jdbc.queryForList("SELECT permission FROM role_permissions WHERE role = ?",
                        String.class, role)
                .stream().collect(Collectors.toSet());
    }

    /** Does this permission code exist in the catalog? */
    public boolean exists(String code) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM permissions WHERE code = ?",
                Integer.class, code);
        return n != null && n > 0;
    }

    /**
     * Replace a role's permission set atomically. Callers must validate the
     * codes first and enforce the admin-role guard.
     */
    public void replaceRolePermissions(String role, Set<String> permissions) {
        jdbc.update("DELETE FROM role_permissions WHERE role = ?", role);
        List<Object[]> batch = permissions.stream()
                .map(p -> new Object[]{role, p})
                .toList();
        jdbc.batchUpdate("INSERT INTO role_permissions (role, permission) VALUES (?, ?)", batch);
    }

    /** One catalog row. */
    public record PermissionRow(String code, String description) {
    }

    /** All known permission codes (from the enum — the catalog is fixed). */
    public static Set<String> knownCodes() {
        return java.util.Arrays.stream(Permission.values())
                .map(Permission::code)
                .collect(Collectors.toSet());
    }
}
