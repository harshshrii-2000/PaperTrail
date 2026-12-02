package com.papertrail.service;

import com.papertrail.entity.User;

/**
 * Audit-trail writer (interface — injected by interface, polymorphism).
 *
 * <p>Implementations must never throw: a logging failure is reported to the
 * console, never to the caller, so auditing can never break the action being
 * audited.
 */
public interface AuditService {

    /**
     * Append one event to the audit trail.
     *
     * @param actor      the acting user, or null for system events
     * @param action     e.g. "DOCUMENT_UPLOADED"
     * @param entityType e.g. "DOCUMENT", "USER"
     * @param entityId   may be null
     * @param detailsJson JSON detail payload (already serialized)
     * @param ip         client IP (may be "")
     * @param demo       true keeps the event in the demo workspace
     */
    void log(User actor, String action, String entityType, Long entityId,
             String detailsJson, String ip, boolean demo);

    /** Shut down any background resources (idempotent). */
    default void shutdown() {
    }
}
