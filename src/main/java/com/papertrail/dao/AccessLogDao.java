package com.papertrail.dao;

import com.papertrail.entity.AuditEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/**
 * The access log is a <em>view</em> over the audit trail: every
 * {@code DOCUMENT_VIEWED} / {@code DOCUMENT_DOWNLOADED} event, joined to the
 * document title. It has no table of its own — reads go through
 * {@link AuditLogDao#MAPPER} plus the joined title column.
 */
@Repository
public class AccessLogDao {

    private final JdbcTemplate jdbc;

    public AccessLogDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Paginated access entries with optional filters (document, actor,
     * type VIEW/DOWNLOAD). The access type lives inside the JSON
     * {@code details} payload, so it is filtered in Java — portable across
     * H2 and MySQL without engine-specific JSON functions.
     */
    public List<AuditEvent> search(boolean demo, Long documentId, String actor, String type,
                                   int limit, int offset) {
        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        where.add("a.is_demo = ?");
        params.add(demo ? 1 : 0);
        where.add("a.action IN ('DOCUMENT_VIEWED','DOCUMENT_DOWNLOADED')");
        if (documentId != null) {
            where.add("a.entity_id = ?");
            params.add(documentId);
        }
        if (actor != null && !actor.isBlank()) {
            where.add("a.actor_name LIKE ?");
            params.add("%" + actor + "%");
        }
        List<AuditEvent> rows = jdbc.query(
                "SELECT a.*, d.title AS document_title FROM audit_events a " +
                "LEFT JOIN documents d ON d.id = a.entity_id " +
                "WHERE " + String.join(" AND ", where) + " ORDER BY a.created_at DESC",
                AuditLogDao.MAPPER, params.toArray());
        // Filter the JSON access_type in Java (portable across databases).
        return rows.stream()
                .filter(e -> type == null || type.isBlank() || type.equals(accessTypeOf(e)))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    /** Count entries matching the same filters (type filter applied in Java). */
    public long countSearch(boolean demo, Long documentId, String actor, String type) {
        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        where.add("a.is_demo = ?");
        params.add(demo ? 1 : 0);
        where.add("a.action IN ('DOCUMENT_VIEWED','DOCUMENT_DOWNLOADED')");
        if (documentId != null) {
            where.add("a.entity_id = ?");
            params.add(documentId);
        }
        if (actor != null && !actor.isBlank()) {
            where.add("a.actor_name LIKE ?");
            params.add("%" + actor + "%");
        }
        if (type == null || type.isBlank()) {
            Long n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit_events a WHERE " + String.join(" AND ", where),
                    Long.class, params.toArray());
            return n == null ? 0 : n;
        }
        // With a type filter, count in Java over the (small) filtered set.
        return jdbc.query(
                "SELECT a.*, d.title AS document_title FROM audit_events a " +
                "LEFT JOIN documents d ON d.id = a.entity_id " +
                "WHERE " + String.join(" AND ", where) + " ORDER BY a.created_at DESC",
                AuditLogDao.MAPPER, params.toArray())
                .stream().filter(e -> type.equals(accessTypeOf(e))).count();
    }

    // (reuses AuditLogDao.MAPPER directly — see the queries above)

    /** Extract "VIEW"/"DOWNLOAD" from the event's details JSON. */
    static String accessTypeOf(AuditEvent e) {
        String d = e.getDetails();
        if (d != null && d.contains("\"access_type\":\"DOWNLOAD\"")) return "DOWNLOAD";
        if (d != null && d.contains("DOWNLOAD")) return "DOWNLOAD";
        return "VIEW";
    }
}
