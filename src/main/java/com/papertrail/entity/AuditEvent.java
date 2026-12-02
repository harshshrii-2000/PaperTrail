package com.papertrail.entity;

/**
 * One audit event. The table is append-only by design: the application issues
 * INSERTs only — no UPDATE/DELETE path exists anywhere in the codebase.
 */
public class AuditEvent extends BaseEntity {
    private Long actorId;
    private String actorName;
    private String action;      // e.g. DOCUMENT_UPLOADED, ACCESS_DENIED
    private String entityType;  // e.g. DOCUMENT, USER, PERMISSION
    private Long entityId;
    private String details;     // JSON payload
    private String ip;
    private boolean demo;
    private String createdAt;
    private String documentTitle; // joined for the access log view

    public Long getActorId() { return actorId; }
    public void setActorId(Long actorId) { this.actorId = actorId; }
    public String getActorName() { return actorName; }
    public void setActorName(String actorName) { this.actorName = actorName; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public Long getEntityId() { return entityId; }
    public void setEntityId(Long entityId) { this.entityId = entityId; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getDocumentTitle() { return documentTitle; }
    public void setDocumentTitle(String documentTitle) { this.documentTitle = documentTitle; }
}
