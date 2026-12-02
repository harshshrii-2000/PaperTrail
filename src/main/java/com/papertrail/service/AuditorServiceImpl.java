package com.papertrail.service;

import com.papertrail.dao.AccessLogDao;
import com.papertrail.dao.AuditLogDao;
import com.papertrail.dao.DocumentDao;
import com.papertrail.dao.DocumentVersionDao;
import com.papertrail.dao.UserDao;
import com.papertrail.dto.PageResult;
import com.papertrail.entity.AuditEvent;
import com.papertrail.entity.Document;
import com.papertrail.entity.User;
import com.papertrail.exception.ResourceNotFoundException;
import com.papertrail.util.CsvUtil;
import com.papertrail.util.EntityUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auditor queries. Strictly read-only: no method here mutates anything.
 * All queries are workspace-scoped, so auditors only ever see their own
 * workspace's trail.
 */
@Service
public class AuditorServiceImpl implements AuditorService {

    /** Hard cap on events pulled for the access-log window and the CSV export. */
    private static final int MAX_EXPORT_EVENTS = 5000;

    private final AuditLogDao auditLogDao;
    private final AccessLogDao accessLogDao;
    private final DocumentDao documentDao;
    private final DocumentVersionDao versionDao;
    private final UserDao userDao;
    private final DocumentServiceImpl documents; // for DTO shaping

    public AuditorServiceImpl(AuditLogDao auditLogDao, AccessLogDao accessLogDao,
                              DocumentDao documentDao, DocumentVersionDao versionDao,
                              UserDao userDao, DocumentServiceImpl documents) {
        this.auditLogDao = auditLogDao;
        this.accessLogDao = accessLogDao;
        this.documentDao = documentDao;
        this.versionDao = versionDao;
        this.userDao = userDao;
        this.documents = documents;
    }

    @Override
    public PageResult<AuditEvent> events(User auditor, String actor, String action,
                                        String entityType, Long entityId,
                                        String from, String to, int page, int size) {
        boolean demo = auditor.isDemo();
        List<AuditEvent> rows = auditLogDao.search(demo, actor, action, entityType,
                entityId, from, to, size, page * size);
        long total = auditLogDao.countSearch(demo, actor, action, entityType, entityId, from, to);
        return PageResult.of(rows, page, size, total);
    }

    @Override
    public PageResult<AuditEvent> access(User auditor, Long documentId, String actor,
                                        String type, int page, int size) {
        boolean demo = auditor.isDemo();
        // Fetch a bounded window, then paginate in memory (type filter is in-Java).
        int fetch = Math.min(MAX_EXPORT_EVENTS, size * (page + 1) + size);
        List<AuditEvent> all = accessLogDao.search(demo, documentId, actor, type, fetch, 0);
        long total = accessLogDao.countSearch(demo, documentId, actor, type);
        int fromIdx = Math.min(page * size, all.size());
        int toIdx = Math.min(fromIdx + size, all.size());
        return PageResult.of(all.subList(fromIdx, toIdx), page, size, total);
    }

    @Override
    public Map<String, Object> kpis(User auditor) {
        boolean demo = auditor.isDemo();
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("documents", documentDao.countActiveByDemo(demo));
        kpis.put("versions", versionDao.countByDemo(demo));
        kpis.put("complete_trails", auditLogDao.countDocumentsWithTrail(demo));
        kpis.put("denied_attempts_7d", auditLogDao.countDeniedLast7Days(demo));
        kpis.put("users", userDao.countActiveByDemo(demo));
        kpis.put("storage_bytes", versionDao.sumBytesByDemo(demo));
        return kpis;
    }

    @Override
    public Map<String, Object> documentTimeline(User auditor, long documentId) {
        boolean demo = auditor.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(documentId, demo),
                "Document not found.");
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("id", d.getId());
        doc.put("title", d.getTitle());
        doc.put("owner", d.getOwnerName());
        doc.put("deleted", d.isDeleted());
        List<Object> versions = new ArrayList<>(
                versionDao.findByDocumentAsc(d.getId()).stream()
                        .map(documents::toVersionDto).toList());
        List<AuditEvent> events = auditLogDao.findByDocument(d.getId(), demo);
        return Map.of("document", doc, "versions", versions, "events", events);
    }

    @Override
    public String exportCsv(User auditor) {
        boolean demo = auditor.isDemo();
        List<AuditEvent> rows = auditLogDao.search(demo, null, null, null, null, null, null, MAX_EXPORT_EVENTS, 0);
        List<String> header = List.of("id", "created_at", "actor", "action",
                "entity_type", "entity_id", "ip", "details");
        List<List<Object>> body = rows.stream()
                .map(r -> List.<Object>of(nvl(r.getId()), nvl(r.getCreatedAt()),
                        nvl(r.getActorName()), nvl(r.getAction()), nvl(r.getEntityType()),
                        nvl(r.getEntityId()), nvl(r.getIp()), nvl(r.getDetails())))
                .toList();
        return CsvUtil.build(header, body);
    }

    /** Null-safe cell: List.of rejects nulls (e.g. ACCESS_DENIED has no entity_id). */
    private static Object nvl(Object o) {
        return o == null ? "" : o;
    }

    @Override
    public String exportFileName() {
        return "papertrail-audit-" + LocalDate.now() + ".csv";
    }
}
