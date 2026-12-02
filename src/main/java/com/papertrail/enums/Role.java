package com.papertrail.enums;

/**
 * The three workspace roles. The string {@code code} is what is stored in the
 * {@code users.role} column and carried in JSON — it matches the reference
 * implementation exactly ('admin' | 'employee' | 'auditor').
 */
public enum Role {
    ADMIN("admin"),
    EMPLOYEE("employee"),
    AUDITOR("auditor");

    private final String code;

    Role(String code) {
        this.code = code;
    }

    /** The database/JSON code for this role. */
    public String code() {
        return code;
    }

    /**
     * Resolve a role from its stored code (case-insensitive).
     *
     * @param code the stored code, e.g. "admin"
     * @return the matching role
     * @throws IllegalArgumentException when the code is unknown
     */
    public static Role fromCode(String code) {
        for (Role r : values()) {
            if (r.code.equalsIgnoreCase(code)) {
                return r;
            }
        }
        throw new IllegalArgumentException("Unknown role: " + code);
    }
}
