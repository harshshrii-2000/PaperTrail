package com.papertrail.dao;

import com.papertrail.entity.AuditEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JDBC data access for {@code audit_events}.
 *
 * <p>The table is append-only: this DAO exposes INSERT and SELECT only. No
 * UPDATE/DELETE method exists anywhere, so history cannot be rewritten.
 */
@Repository
public class AuditLogDao implements GenericDao<AuditEvent, Long> {

    private final JdbcTemplate jdbc;

    public AuditLogDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Maps an audit row (plus optional joined document title) to an event. */
    static final RowMapper<AuditEvent> MAPPER = (rs, n) -> {
        AuditEvent e = new AuditEvent();
        e.setId(rs.getLong("id"));
        long actor = rs.getLong("actor_id");
        e.setActorId(rs.wasNull() ? null : actor);
        e.setActorName(rs.getString("actor_name"));
        e.setAction(rs.getString("action"));
        e.setEntityType(rs.getString("entity_type"));
        long ent = rs.getLong("entity_id");
        e.setEntityId(rs.wasNull() ? null : ent);
        e.setDetails(rs.getString("details"));
        e.setIp(rs.getString("ip"));
        e.setDemo(rs.getInt("is_demo") == 1);
        e.setCreatedAt(rs.getString("created_at"));
        try {
            e.setDocumentTitle(rs.getString("document_title"));
        } catch (Exception ignored) {
            // only the access-log query joins the title
        }
        return e;
    };

    @Override
    public Optional<AuditEvent> findById(Long id) {
        List<AuditEvent> rows = jdbc.query("SELECT * FROM audit_events WHERE id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<AuditEvent> findAll() {
        return jdbc.query("SELECT * FROM audit_events ORDER BY created_at DESC", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        // Append-only: deleting audit events is not supported.
        throw new UnsupportedOperationException("audit_events is append-only");
    }

    /**
     * Append one event to the trail. Never throws to the caller — a logging
     * failure is reported to the console so auditing can never break the
     * action being audited.
     */
    public void insert(Long actorId, String actorName, String action, String entityType,
                       Long entityId, String detailsJson, String ip, boolean demo, String createdAt) {
        try {
            jdbc.update(con -> {
                PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO audit_events (actor_id, actor_name, action, entity_type, " +
                        "entity_id, details, ip, is_demo, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)");
                if (actorId == null) ps.setNull(1, java.sql.Types.BIGINT);
                else ps.setLong(1, actorId);
                ps.setString(2, actorName);
                ps.setString(3, action);
                ps.setString(4, entityType);
                if (entityId == null) ps.setNull(5, java.sql.Types.BIGINT);
                else ps.setLong(5, entityId);
                ps.setString(6, detailsJson);
                ps.setString(7, ip);
                ps.setInt(8, demo ? 1 : 0);
                ps.setString(9, createdAt);
                return ps;
            });
        } catch (Exception e) {
            System.err.println("[audit] failed to write audit event: " + e.getMessage());
        }
    }

    /**
     * Append many events in ONE JDBC batch round-trip ({@code batchUpdate}).
     *
     * <p>Used by {@code DemoSeeder}, which writes the whole seeded trail at
     * once: one network round-trip instead of N, and one transaction for the
     * batch. Like {@link #insert}, it never throws to the caller.
     *
     * @return per-statement update counts (empty array when the batch failed)
     */
    public int[] batchInsert(List<AuditEvent> events) {
        if (events == null || events.isEmpty()) return new int[0];
        try {
            List<Object[]> batch = new ArrayList<>(events.size());
            for (AuditEvent e : events) {
                batch.add(new Object[]{
                        e.getActorId(), e.getActorName(), e.getAction(),
                        e.getEntityType(), e.getEntityId(), e.getDetails(),
                        e.getIp(), e.isDemo() ? 1 : 0, e.getCreatedAt()});
            }
            return jdbc.batchUpdate(
                    "INSERT INTO audit_events (actor_id, actor_name, action, entity_type, " +
                    "entity_id, details, ip, is_demo, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    batch);
        } catch (Exception e) {
            System.err.println("[audit] failed to batch-write audit events: " + e.getMessage());
            return new int[0];
        }
    }

    /**
     * Paginated, filtered audit trail — mirrors the reference query exactly:
     * actor (LIKE), action, entity_type, entity_id, from/to date filters.
     */
    public List<AuditEvent> search(boolean demo, String actor, String action, String entityType,
                                   Long entityId, String from, String to, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(demo, actor, action, entityType, entityId, from, to, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT * FROM audit_events a WHERE " + where +
                        " ORDER BY a.created_at DESC LIMIT ? OFFSET ?",
                MAPPER, params.toArray());
    }

    /** Count rows matching the same filters as {@link #search}. */
    public long countSearch(boolean demo, String actor, String action, String entityType,
                            Long entityId, String from, String to) {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(demo, actor, action, entityType, entityId, from, to, params);
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_events a WHERE " + where,
                Long.class, params.toArray());
        return n == null ? 0 : n;
    }

    private String buildWhere(boolean demo, String actor, String action, String entityType,
                              Long entityId, String from, String to, List<Object> params) {
        List<String> where = new ArrayList<>();
        where.add("a.is_demo = ?");
        params.add(demo ? 1 : 0);
        if (actor != null && !actor.isBlank()) {
            where.add("a.actor_name LIKE ?");
            params.add("%" + actor + "%");
        }
        if (action != null && !action.isBlank()) {
            where.add("a.action = ?");
            params.add(action);
        }
        if (entityType != null && !entityType.isBlank()) {
            where.add("a.entity_type = ?");
            params.add(entityType);
        }
        if (entityId != null) {
            where.add("a.entity_id = ?");
            params.add(entityId);
        }
        // ISO-8601 strings compare lexicographically — date prefix match works.
        if (from != null && !from.isBlank()) {
            where.add("a.created_at >= ?");
            params.add(from);
        }
        if (to != null && !to.isBlank()) {
            where.add("a.created_at <= ?");
            params.add(to + "T23:59:59Z");
        }
        return String.join(" AND ", where);
    }

    /** Every event touching one document, chronologically (for the timeline). */
    public List<AuditEvent> findByDocument(Long documentId, boolean demo) {
        return jdbc.query(
                "SELECT * FROM audit_events WHERE entity_type = 'DOCUMENT' AND entity_id = ? " +
                "AND is_demo = ? ORDER BY created_at ASC",
                MAPPER, documentId, demo ? 1 : 0);
    }

    /** Count of ACCESS_DENIED events in the last 7 days (KPI). */
    public long countDeniedLast7Days(boolean demo) {
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE is_demo = ? AND action = 'ACCESS_DENIED' " +
                "AND created_at >= ?", Long.class, demo ? 1 : 0, sevenDaysAgo());
        return n == null ? 0 : n;
    }

    /** Distinct documents with at least one trail event (KPI). */
    public long countDocumentsWithTrail(boolean demo) {
        Long n = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT entity_id) FROM audit_events " +
                "WHERE is_demo = ? AND entity_type = 'DOCUMENT'", Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }

    /** Event count in one workspace (KPI). */
    public long countByDemo(boolean demo) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE is_demo = ?",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }

    private static String sevenDaysAgo() {
        return java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS).toString();
    }
}
