package com.papertrail.dao;

import com.papertrail.dto.DocumentDetail;
import com.papertrail.entity.Document;
import com.papertrail.entity.DocumentVersion;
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
 * JDBC data access for {@code documents} (Spring JdbcTemplate over
 * {@code java.sql.PreparedStatement} — see {@link UserDao} for the pattern).
 */
@Repository
public class DocumentDao implements GenericDao<Document, Long> {

    private final JdbcTemplate jdbc;

    public DocumentDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Maps the joined document row (category + owner names) to a Document. */
    static final RowMapper<Document> MAPPER = (rs, n) -> {
        Document d = new Document();
        d.setId(rs.getLong("id"));
        d.setTitle(rs.getString("title"));
        d.setDescription(rs.getString("description"));
        long cat = rs.getLong("category_id");
        d.setCategoryId(rs.wasNull() ? null : cat);
        d.setTags(rs.getString("tags"));
        d.setOwnerId(rs.getLong("owner_id"));
        d.setCurrentVersion(rs.getInt("current_version"));
        d.setDeleted(rs.getInt("deleted") == 1);
        d.setDemo(rs.getInt("is_demo") == 1);
        d.setCreatedAt(rs.getString("created_at"));
        d.setUpdatedAt(rs.getString("updated_at"));
        try {
            d.setCategoryName(rs.getString("category_name"));
            d.setOwnerName(rs.getString("owner_name"));
        } catch (Exception ignored) {
            // plain (non-joined) selects don't carry these columns
        }
        return d;
    };

    private static final String JOIN =
            "SELECT d.*, c.name AS category_name, u.name AS owner_name " +
            "FROM documents d " +
            "LEFT JOIN categories c ON c.id = d.category_id " +
            "LEFT JOIN users u ON u.id = d.owner_id ";

    @Override
    public Optional<Document> findById(Long id) {
        List<Document> rows = jdbc.query(JOIN + "WHERE d.id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<Document> findAll() {
        return jdbc.query(JOIN + "ORDER BY d.updated_at DESC", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM documents", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM documents WHERE id = ?", id);
    }

    /** Find a document inside one workspace (demo or real). */
    public Optional<Document> findByIdAndDemo(Long id, boolean demo) {
        List<Document> rows = jdbc.query(JOIN + "WHERE d.id = ? AND d.is_demo = ?",
                MAPPER, id, demo ? 1 : 0);
        return rows.stream().findFirst();
    }

    /**
     * Fetch a document WITH all of its versions in a SINGLE query.
     *
     * <p>Uses a {@code ResultSetExtractor} (not a {@code RowMapper}): the join
     * returns one row per version, and the extractor assembles the parent
     * {@link Document} once plus the child version list — one round-trip
     * instead of 1+N queries. Versions arrive newest-first with uploader
     * names, exactly like {@code DocumentVersionDao.findByDocumentDesc}.
     */
    public Optional<DocumentDetail> findDocumentWithVersions(long id, boolean demo) {
        String sql =
                "SELECT d.*, c.name AS category_name, u.name AS owner_name, " +
                "v.id AS v_id, v.version_no AS v_version_no, v.file_path AS v_file_path, " +
                "v.file_name AS v_file_name, v.file_size AS v_file_size, " +
                "v.checksum AS v_checksum, v.uploaded_by AS v_uploaded_by, " +
                "v.uploaded_at AS v_uploaded_at, uu.name AS uploader_name " +
                "FROM documents d " +
                "LEFT JOIN categories c ON c.id = d.category_id " +
                "LEFT JOIN users u ON u.id = d.owner_id " +
                "LEFT JOIN document_versions v ON v.document_id = d.id " +
                "LEFT JOIN users uu ON uu.id = v.uploaded_by " +
                "WHERE d.id = ? AND d.is_demo = ? " +
                "ORDER BY v.version_no DESC";
        return jdbc.query(sql, rs -> {
            Document doc = null;
            List<DocumentVersion> versions = new ArrayList<>();
            while (rs.next()) {
                if (doc == null) {
                    doc = MAPPER.mapRow(rs, 0);
                }
                if (rs.getObject("v_id") != null) {
                    DocumentVersion ver = new DocumentVersion();
                    ver.setId(rs.getLong("v_id"));
                    ver.setDocumentId(id);
                    ver.setVersionNo(rs.getInt("v_version_no"));
                    ver.setFilePath(rs.getString("v_file_path"));
                    ver.setFileName(rs.getString("v_file_name"));
                    ver.setFileSize(rs.getLong("v_file_size"));
                    ver.setChecksum(rs.getString("v_checksum"));
                    ver.setUploadedBy(rs.getLong("v_uploaded_by"));
                    ver.setUploadedAt(rs.getString("v_uploaded_at"));
                    ver.setUploaderName(rs.getString("uploader_name"));
                    versions.add(ver);
                }
            }
            return doc == null
                    ? Optional.<DocumentDetail>empty()
                    : Optional.of(new DocumentDetail(doc, List.copyOf(versions)));
        }, id, demo ? 1 : 0);
    }

    /**
     * Search documents with optional filters — mirrors the reference query:
     * q matches title/description/tags/owner name; category by name; tag;
     * mine restricts to the caller's uploads; auditors may include deleted.
     */
    public List<Document> search(boolean demo, String q, String category, String tag,
                                 Long mineOwnerId, boolean includeDeleted,
                                 int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(demo, q, category, tag, mineOwnerId, includeDeleted, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query(JOIN + "WHERE " + where + " ORDER BY d.updated_at DESC LIMIT ? OFFSET ?",
                MAPPER, params.toArray());
    }

    /** Count rows matching the same filters as {@link #search}. */
    public long countSearch(boolean demo, String q, String category, String tag,
                            Long mineOwnerId, boolean includeDeleted) {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(demo, q, category, tag, mineOwnerId, includeDeleted, params);
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM documents d " +
                "LEFT JOIN categories c ON c.id = d.category_id " +
                "LEFT JOIN users u ON u.id = d.owner_id WHERE " + where,
                Long.class, params.toArray());
        return n == null ? 0 : n;
    }

    private String buildWhere(boolean demo, String q, String category, String tag,
                              Long mineOwnerId, boolean includeDeleted, List<Object> params) {
        List<String> where = new ArrayList<>();
        where.add("d.is_demo = ?");
        params.add(demo ? 1 : 0);
        if (mineOwnerId != null) {
            where.add("d.owner_id = ?");
            params.add(mineOwnerId);
        }
        if (!includeDeleted) {
            where.add("d.deleted = 0");
        }
        if (q != null && !q.isBlank()) {
            where.add("(d.title LIKE ? OR d.description LIKE ? OR d.tags LIKE ? OR u.name LIKE ?)");
            String like = "%" + q + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (category != null && !category.isBlank()) {
            where.add("c.name = ?");
            params.add(category);
        }
        if (tag != null && !tag.isBlank()) {
            where.add("d.tags LIKE ?");
            params.add("%" + tag.toLowerCase() + "%");
        }
        return String.join(" AND ", where);
    }

    /** Insert a document row; returns the generated id. */
    public long insert(String title, String description, Long categoryId, String tags,
                       Long ownerId, boolean demo, String now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO documents (title, description, category_id, tags, owner_id, " +
                    "current_version, is_demo, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, title);
            ps.setString(2, description);
            if (categoryId == null) ps.setNull(3, java.sql.Types.BIGINT);
            else ps.setLong(3, categoryId);
            ps.setString(4, tags);
            ps.setLong(5, ownerId);
            ps.setInt(6, demo ? 1 : 0);
            ps.setString(7, now);
            ps.setString(8, now);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** Update document metadata (title/description/category/tags). */
    public void updateMetadata(Long id, String title, String description, Long categoryId,
                               String tags, String now) {
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "UPDATE documents SET title = COALESCE(?, title), " +
                    "description = COALESCE(?, description), category_id = ?, tags = ?, " +
                    "updated_at = ? WHERE id = ?");
            ps.setString(1, title);
            ps.setString(2, description);
            if (categoryId == null) ps.setNull(3, java.sql.Types.BIGINT);
            else ps.setLong(3, categoryId);
            ps.setString(4, tags);
            ps.setString(5, now);
            ps.setLong(6, id);
            return ps;
        });
    }

    /** Advance current_version after a new version is stored. */
    public void updateCurrentVersion(Long id, int version, String now) {
        jdbc.update("UPDATE documents SET current_version = ?, updated_at = ? WHERE id = ?",
                version, now, id);
    }

    /** Soft delete: flag only — versions and history survive. */
    public void softDelete(Long id, String now) {
        jdbc.update("UPDATE documents SET deleted = 1, updated_at = ? WHERE id = ?", now, id);
    }

    /** Undo a soft delete. */
    public void restore(Long id, String now) {
        jdbc.update("UPDATE documents SET deleted = 0, updated_at = ? WHERE id = ?", now, id);
    }

    /** Count non-deleted documents in one workspace. */
    public long countActiveByDemo(boolean demo) {
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM documents WHERE is_demo = ? AND deleted = 0",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }
}
