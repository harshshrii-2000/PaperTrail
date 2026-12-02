package com.papertrail.entity;

/** A PaperTrail user: administrator, employee, or auditor. */
public class User extends BaseEntity {
    private String name;
    private String email;
    private String role;       // 'admin' | 'employee' | 'auditor' (see Role)
    private boolean active;
    private boolean demo;      // is_demo: 1 = demo workspace, 0 = real workspace
    private String createdAt;  // ISO-8601 UTC string

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
