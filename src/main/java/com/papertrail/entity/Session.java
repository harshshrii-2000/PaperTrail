package com.papertrail.entity;

/** A server-side session: an opaque token carried in the httpOnly cookie. */
public class Session extends BaseEntity {
    private Long userId;
    private String token;      // 64 hex chars (256 bits of randomness)
    private String expiresAt;  // ISO-8601 UTC
    private String createdAt;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getExpiresAt() { return expiresAt; }
    public void setExpiresAt(String expiresAt) { this.expiresAt = expiresAt; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
