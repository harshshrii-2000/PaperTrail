package com.papertrail.dao;

import com.papertrail.entity.DocumentVersion;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

/** JDBC data access for {@code document_versions} (immutable version rows). */
@Repository
public class DocumentVersionDao implements GenericDao<DocumentVersion, Long> {

    private final JdbcTemplate jdbc;

    public DocumentVersionDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Maps the joined version row (uploader name) to a DocumentVersion. */
    static final RowMapper<DocumentVersion> MAPPER = (rs, n) -> {
        DocumentVersion v = new DocumentVersion();
        v.setId(rs.getLong("id"));
        v.setDocumentId(rs.getLong("document_id"));
        v.setVersionNo(rs.getInt("version_no"));
        v.setFilePath(rs.getString("file_path"));
        v.setFileName(rs.getString("file_name"));
        v.setFileSize(rs.getLong("file_size"));
        v.setChecksum(rs.getString("checksum"));
        v.setUploadedBy(rs.getLong("uploaded_by"));
        v.setUploadedAt(rs.getString("uploaded_at"));
        try {
            v.setUploaderName(rs.getString("uploader_name"));
        } catch (Exception ignored) {
            // non-joined selects don't carry this column
        }
        return v;
    };

    private static final String JOIN =
            "SELECT v.*, u.name AS uploader_name FROM document_versions v " +
            "LEFT JOIN users u ON u.id = v.uploaded_by ";

    @Override
    public Optional<DocumentVersion> findById(Long id) {
        List<DocumentVersion> rows = jdbc.query(JOIN + "WHERE v.id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<DocumentVersion> findAll() {
        return jdbc.query(JOIN + "ORDER BY v.id", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM document_versions", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM document_versions WHERE id = ?", id);
    }

    /** All versions of a document, newest first (for the detail view). */
    public List<DocumentVersion> findByDocumentDesc(Long documentId) {
        return jdbc.query(JOIN + "WHERE v.document_id = ? ORDER BY v.version_no DESC",
                MAPPER, documentId);
    }

    /** All versions of a document, oldest first (for the audit timeline). */
    public List<DocumentVersion> findByDocumentAsc(Long documentId) {
        return jdbc.query(JOIN + "WHERE v.document_id = ? ORDER BY v.version_no ASC",
                MAPPER, documentId);
    }

    /** One specific version of a document. */
    public Optional<DocumentVersion> findVersion(Long documentId, int versionNo) {
        List<DocumentVersion> rows = jdbc.query(JOIN + "WHERE v.document_id = ? AND v.version_no = ?",
                MAPPER, documentId, versionNo);
        return rows.stream().findFirst();
    }

    /**
     * Duplicate detection: does this owner already have a non-deleted document
     * in this workspace with a version carrying this checksum?
     *
     * @return the existing document id, or empty
     */
    public Optional<Long> findDuplicateDocument(boolean demo, String checksum, Long ownerId) {
        List<Long> rows = jdbc.query(
                "SELECT d.id FROM documents d JOIN document_versions v ON v.document_id = d.id " +
                "WHERE d.is_demo = ? AND d.deleted = 0 AND v.checksum = ? AND d.owner_id = ? LIMIT 1",
                (rs, n) -> rs.getLong("id"), demo ? 1 : 0, checksum, ownerId);
        return rows.stream().findFirst();
    }

    /** Insert a version row; returns the generated id. */
    public long insert(Long documentId, int versionNo, String filePath, String fileName,
                       long fileSize, String checksum, Long uploadedBy, String uploadedAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO document_versions (document_id, version_no, file_path, file_name, " +
                    "file_size, checksum, uploaded_by, uploaded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, documentId);
            ps.setInt(2, versionNo);
            ps.setString(3, filePath);
            ps.setString(4, fileName);
            ps.setLong(5, fileSize);
            ps.setString(6, checksum);
            ps.setLong(7, uploadedBy);
            ps.setString(8, uploadedAt);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** Total stored bytes across a workspace (for the auditor KPIs). */
    public long sumBytesByDemo(boolean demo) {
        Long n = jdbc.queryForObject(
                "SELECT COALESCE(SUM(v.file_size), 0) FROM document_versions v " +
                "JOIN documents d ON d.id = v.document_id WHERE d.is_demo = ?",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }

    /** Version-row count across a workspace. */
    public long countByDemo(boolean demo) {
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_versions v " +
                "JOIN documents d ON d.id = v.document_id WHERE d.is_demo = ?",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }
}
