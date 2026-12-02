package com.papertrail.enums;

/**
 * The permission catalog: every capability the server checks before serving a
 * request. The set is fixed here and seeded into the {@code permissions}
 * table by Flyway (V2); the per-role grants live in {@code role_permissions}
 * and can be edited at runtime by administrators (real workspace only).
 */
public enum Permission {
    USERS_MANAGE("users:manage", "Create, update, activate/deactivate, delete users"),
    ROLES_MANAGE("roles:manage", "View roles and change their permission sets"),
    CATEGORIES_MANAGE("categories:manage", "Create, rename, delete document categories"),
    SYSTEM_MANAGE("system:manage", "View system status and change settings"),
    DOCUMENT_CREATE("document:create", "Create document records and upload files"),
    DOCUMENT_EDIT("document:edit", "Edit document metadata"),
    DOCUMENT_VERSION("document:version", "Upload a new version of a document"),
    DOCUMENT_SEARCH("document:search", "Search and list documents"),
    DOCUMENT_VIEW("document:view", "Open document detail and version history"),
    DOCUMENT_DOWNLOAD("document:download", "Download file bytes of any version"),
    DOCUMENT_DELETE("document:delete", "Soft-delete and restore documents"),
    AUDIT_VIEW("audit:view", "Read audit and access logs, export CSV"),
    REPORT_GENERATE("report:generate", "Compliance summary and per-document history");

    private final String code;
    private final String description;

    Permission(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /** The code stored in the database and checked on every request. */
    public String code() {
        return code;
    }

    /** Human-readable description shown in the admin permission matrix. */
    public String description() {
        return description;
    }

    /**
     * Resolve a permission from its code.
     *
     * @param code e.g. "document:download"
     * @return the matching permission
     * @throws IllegalArgumentException when the code is unknown
     */
    public static Permission fromCode(String code) {
        for (Permission p : values()) {
            if (p.code.equals(code)) {
                return p;
            }
        }
        throw new IllegalArgumentException("Unknown permission: " + code);
    }
}
