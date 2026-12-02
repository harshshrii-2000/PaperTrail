package com.papertrail.web;

import com.papertrail.dto.PageResult;
import com.papertrail.entity.AuditEvent;
import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.service.AuditorService;
import com.papertrail.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * {@code /api/auditor} — read-only auditor surface: audit trail, access log,
 * KPIs, per-document timelines, CSV export. All scoped to the caller's
 * workspace; all require {@code audit:view}.
 */
@RestController
@RequestMapping("/api/auditor")
public class AuditorController {

    private final AuthService auth;
    private final AuditorService auditor;

    public AuditorController(AuthService auth, AuditorService auditor) {
        this.auth = auth;
        this.auditor = auditor;
    }

    /** GET /api/auditor/events — filtered, paged audit trail. */
    @GetMapping("/events")
    public PageResult<AuditEvent> events(
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(name = "entity_type", required = false) String entityType,
            @RequestParam(name = "entity_id", required = false) Long entityId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.AUDIT_VIEW.code());
        return auditor.events(user, actor, action, entityType, entityId, from, to,
                Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    /** GET /api/auditor/access — who viewed/downloaded what (document filter ok). */
    @GetMapping("/access")
    public PageResult<AuditEvent> access(
            @RequestParam(name = "document_id", required = false) Long documentId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.AUDIT_VIEW.code());
        return auditor.access(user, documentId, actor, type,
                Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    /** GET /api/auditor/kpis — documents, versions, trails, denied attempts, users. */
    @GetMapping("/kpis")
    public Map<String, Object> kpis(HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.REPORT_GENERATE.code());
        return auditor.kpis(user);
    }

    /** GET /api/auditor/documents/{id}/timeline — document + versions + events. */
    @GetMapping("/documents/{id}/timeline")
    public Map<String, Object> timeline(@PathVariable long id, HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.REPORT_GENERATE.code());
        return auditor.documentTimeline(user, id);
    }

    /** GET /api/auditor/export — full trail as CSV (up to 5000 events). */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.AUDIT_VIEW.code());
        byte[] csv = auditor.exportCsv(user).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(auditor.exportFileName()).build().toString())
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }
}
