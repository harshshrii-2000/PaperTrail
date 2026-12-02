package com.papertrail.entity;

/**
 * A one-time-password challenge. Only the PBKDF2 hash of the 6-digit code is
 * stored — a database leak reveals no usable codes.
 */
public class OtpChallenge extends BaseEntity {
    private String email;
    private String codeHash;   // PBKDF2-HMAC-SHA256 hex (100k iterations)
    private String expiresAt;  // ISO-8601 UTC, 10 minutes after creation
    private int attempts;
    private boolean consumed;
    private String createdAt;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getCodeHash() { return codeHash; }
    public void setCodeHash(String codeHash) { this.codeHash = codeHash; }
    public String getExpiresAt() { return expiresAt; }
    public void setExpiresAt(String expiresAt) { this.expiresAt = expiresAt; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public boolean isConsumed() { return consumed; }
    public void setConsumed(boolean consumed) { this.consumed = consumed; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
