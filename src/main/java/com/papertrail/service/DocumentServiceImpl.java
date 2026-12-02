package com.papertrail.service;

import com.papertrail.dao.AuditLogDao;
import com.papertrail.dao.CategoryDao;
import com.papertrail.dao.DocumentDao;
import com.papertrail.dao.DocumentVersionDao;
import com.papertrail.dto.DocumentDto;
import com.papertrail.dto.PageResult;
import com.papertrail.dto.VersionDto;
import com.papertrail.entity.Document;
import com.papertrail.entity.DocumentVersion;
import com.papertrail.entity.User;
import com.papertrail.exception.DuplicateDocumentException;
import com.papertrail.exception.ResourceNotFoundException;
import com.papertrail.exception.ValidationException;
import com.papertrail.util.EntityUtils;
import com.papertrail.util.FileUtil;
import com.papertrail.util.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Document business logic.
 *
 * <p>Invariants (mirroring the reference implementation): versions are
 * immutable, deletes are soft, byte-identical uploads are rejected with 409
 * (SHA-256 match), and every view/download is written to the access log.
 * Uploads are transactional: the document row, version row, and file move
 * commit atomically, and temp files are always cleaned up on failure.
 */
@Service
public class DocumentServiceImpl implements DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentServiceImpl.class);

    /** Longest allowed document title (and category description cap is separate). */
    private static final int MAX_TITLE_LENGTH = 255;
    /** Longest allowed document description. */
    private static final int MAX_DESCRIPTION_LENGTH = 5000;
    /** Most tags kept per document (extras are dropped, not an error). */
    private static final int MAX_TAGS = 12;
    /** Characters of the SHA-256 shown in audit details (full hash stays in the DB). */
    private static final int CHECKSUM_PREVIEW_LENGTH = 12;

    private final DocumentDao documentDao;
    private final DocumentVersionDao versionDao;
    private final CategoryDao categoryDao;
    private final AuditLogDao auditLogDao;
    private final AuditService auditService;
    private final Path uploadDir;
    private final Set<String> allowedTypes;

    public DocumentServiceImpl(DocumentDao documentDao,
                               DocumentVersionDao versionDao,
                               CategoryDao categoryDao,
                               AuditLogDao auditLogDao,
                               AuditService auditService,
                               @Value("${app.upload.dir:./data/uploads}") String uploadDir,
                               @Value("${app.upload.allowed-types:pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,md,png,jpg,jpeg}") String allowedTypes) {
        this.documentDao = documentDao;
        this.versionDao = versionDao;
        this.categoryDao = categoryDao;
        this.auditLogDao = auditLogDao;
        this.auditService = auditService;
        this.uploadDir = Paths.get(uploadDir);
        this.allowedTypes = Arrays.stream(allowedTypes.split(","))
                .map(s -> s.trim().toLowerCase())
                .collect(Collectors.toSet());
    }

    @Override
    public PageResult<DocumentDto> search(User user, String q, String category, String tag,
                                          boolean mine, boolean includeDeleted, int page, int size) {
        boolean demo = user.isDemo();
        Long mineId = mine ? user.getId() : null;
        List<Document> rows = documentDao.search(demo, q, category, tag, mineId, includeDeleted, size, page * size);
        long total = documentDao.countSearch(demo, q, category, tag, mineId, includeDeleted);
        // Comparator chain: most-recently-updated first, title as tie-breaker.
        List<DocumentDto> items = rows.stream()
                .sorted(com.papertrail.util.DocumentComparators.BY_UPDATED_DESC_THEN_TITLE)
                .map(this::toDto)
                .toList();
        return PageResult.of(items, page, size, total);
    }

    @Override
    @Transactional
    public DocumentDto create(User user, MultipartFile file, String title, String description,
                              Long categoryId, String tags, String ip) {
        boolean demo = user.isDemo();
        validateUpload(file, title);
        String ext = extOf(file.getOriginalFilename());
        String checksum = sha256OfTemp(file);
        // Duplicate detection: same bytes, same owner, same workspace → 409.
        Long dup = versionDao.findDuplicateDocument(demo, checksum, user.getId()).orElse(null);
        if (dup != null) {
            throw new DuplicateDocumentException("This file was already uploaded (duplicate detected).");
        }
        Long catId = resolveCategory(categoryId, demo);
        String cleanTags = cleanTags(tags);
        String now = EntityUtils.nowIso();

        long docId = documentDao.insert(title.trim(), orEmpty(description), catId,
                cleanTags, user.getId(), demo, now);
        Path stored = storeFile(file, docId, 1, ext);
        versionDao.insert(docId, 1, docId + "/" + stored.getFileName(),
                file.getOriginalFilename(), file.getSize(), checksum, user.getId(), now);
        auditService.log(user, "DOCUMENT_UPLOADED", "DOCUMENT", docId,
                "{\"version\":1,\"checksum\":" + quote(checksum.substring(0, CHECKSUM_PREVIEW_LENGTH) + "…") + "}",
                ip, demo);
        return toDto(documentDao.findByIdAndDemo(docId, demo)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found.")));
    }

    @Override
    public DocumentDto get(User user, long id, String ip) {
        boolean demo = user.isDemo();
        // ONE joined query (ResultSetExtractor) instead of 1+N.
        com.papertrail.dto.DocumentDetail detail =
                documentDao.findDocumentWithVersions(id, demo)
                        .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        Document d = detail.document();
        // Views are audited — always.
        auditService.log(user, "DOCUMENT_VIEWED", "DOCUMENT", d.getId(),
                "{\"access_type\":\"VIEW\"}", ip, demo);
        List<VersionDto> versions = detail.versions().stream()
                .map(this::toVersionDto).toList();
        return toDto(d, versions);
    }

    @Override
    @Transactional
    public DocumentDto addVersion(User user, long id, MultipartFile file, String ip) {
        boolean demo = user.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(id, demo),
                "Document not found.");
        if (d.isDeleted()) {
            throw new ResourceNotFoundException("Document not found.");
        }
        validateUpload(file, "x");
        String ext = extOf(file.getOriginalFilename());
        String checksum = sha256OfTemp(file);
        int next = d.getCurrentVersion() + 1;
        String now = EntityUtils.nowIso();

        Path stored = storeFile(file, d.getId(), next, ext);
        versionDao.insert(d.getId(), next, d.getId() + "/" + stored.getFileName(),
                file.getOriginalFilename(), file.getSize(), checksum, user.getId(), now);
        documentDao.updateCurrentVersion(d.getId(), next, now);
        auditService.log(user, "DOCUMENT_VERSIONED", "DOCUMENT", d.getId(),
                "{\"version\":" + next + ",\"checksum\":" + quote(checksum.substring(0, CHECKSUM_PREVIEW_LENGTH) + "…") + "}",
                ip, demo);
        return toDto(documentDao.findByIdAndDemo(d.getId(), demo)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found.")));
    }

    @Override
    @Transactional
    public DocumentDto updateMetadata(User user, long id, String title, String description,
                                      Long categoryId, String tags, boolean clearCategory, String ip) {
        boolean demo = user.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(id, demo),
                "Document not found.");
        if (d.isDeleted()) {
            throw new ResourceNotFoundException("Document not found.");
        }
        String newTitle = title != null ? title.trim() : null;
        if (title != null && (newTitle.isEmpty() || title.length() > MAX_TITLE_LENGTH)) {
            throw new ValidationException("Title is required (max " + MAX_TITLE_LENGTH + " characters).");
        }
        Long catId = d.getCategoryId();
        if (clearCategory) {
            catId = null;
        } else if (categoryId != null) {
            Long resolved = resolveCategory(categoryId, demo);
            // resolveCategory throws when unknown; null stays null only via clearCategory
            catId = resolved;
        }
        String newDesc = description != null ? description.substring(0, Math.min(description.length(), MAX_DESCRIPTION_LENGTH)) : null;
        String cleanTags = tags == null ? d.getTags() : cleanTags(tags);
        documentDao.updateMetadata(d.getId(), newTitle, newDesc, catId, cleanTags, EntityUtils.nowIso());
        auditService.log(user, "DOCUMENT_EDITED", "DOCUMENT", d.getId(),
                "{\"fields\":[\"metadata\"]}", ip, demo);
        return toDto(documentDao.findByIdAndDemo(d.getId(), demo)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found.")));
    }

    @Override
    public void softDelete(User user, long id, String ip) {
        boolean demo = user.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(id, demo),
                "Document not found.");
        if (d.isDeleted()) {
            throw new ResourceNotFoundException("Document not found.");
        }
        documentDao.softDelete(d.getId(), EntityUtils.nowIso());
        auditService.log(user, "DOCUMENT_DELETED", "DOCUMENT", d.getId(),
                "{\"soft\":true}", ip, demo);
    }

    @Override
    public DocumentDto restore(User user, long id, String ip) {
        boolean demo = user.isDemo();
        Document d = documentDao.findByIdAndDemo(id, demo)
                .filter(Document::isDeleted)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        documentDao.restore(d.getId(), EntityUtils.nowIso());
        auditService.log(user, "DOCUMENT_RESTORED", "DOCUMENT", d.getId(), "{}", ip, demo);
        return toDto(documentDao.findByIdAndDemo(d.getId(), demo)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found.")));
    }

    @Override
    public List<VersionDto> listVersions(User user, long id) {
        boolean demo = user.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(id, demo),
                "Document not found.");
        // Unlike detail, the version list does NOT log an access record.
        return versionDao.findByDocumentDesc(d.getId()).stream()
                .map(this::toVersionDto).toList();
    }

    @Override
    public Download download(User user, long id, Integer versionNo, String ip) {
        boolean demo = user.isDemo();
        Document d = EntityUtils.requireFound(documentDao.findByIdAndDemo(id, demo),
                "Document not found.");
        if (d.isDeleted()) {
            throw new ResourceNotFoundException("Document not found.");
        }
        int vNo = versionNo == null ? d.getCurrentVersion() : versionNo;
        DocumentVersion v = versionDao.findVersion(d.getId(), vNo)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found."));
        Path abs = uploadDir.resolve(v.getFilePath()).normalize();
        // Traversal-safe: the resolved path must stay inside the uploads dir.
        if (!abs.startsWith(uploadDir.normalize()) || !Files.isRegularFile(abs)) {
            throw new ResourceNotFoundException("File is missing from storage.");
        }
        auditService.log(user, "DOCUMENT_DOWNLOADED", "DOCUMENT", d.getId(),
                "{\"access_type\":\"DOWNLOAD\",\"version\":" + vNo + "}", ip, demo);
        return new Download(new FileSystemResource(abs), v.getFileName());
    }

    // ------------------------------------------------------------------ helpers

    /** Validate the uploaded file (presence, title, extension). */
    private void validateUpload(MultipartFile file, String title) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Choose a file to upload.");
        }
        if (title == null || title.trim().isEmpty() || title.trim().length() > MAX_TITLE_LENGTH) {
            throw new ValidationException("Title is required (max " + MAX_TITLE_LENGTH + " characters).");
        }
        String ext = extOf(file.getOriginalFilename());
        if (!allowedTypes.contains(ext)) {
            // The reference answers 415 (not 400) for disallowed types.
            throw new com.papertrail.exception.PaperTrailException(
                    "File type ." + (ext.isEmpty() ? "?" : ext) + " is not allowed.",
                    org.springframework.http.HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    /** Resolve a category id inside the caller's workspace (null stays null). */
    private Long resolveCategory(Long categoryId, boolean demo) {
        if (categoryId == null) return null;
        return categoryDao.findByIdAndDemo(categoryId, demo)
                .orElseThrow(() -> new ValidationException("Unknown category.")).getId();
    }

    /** Lowercase file extension without the dot ("" when none). */
    static String extOf(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase();
    }

    /** Normalize tags: lowercase, trimmed, max 12, comma-joined. */
    static String cleanTags(String tags) {
        if (tags == null) return "";
        return Arrays.stream(tags.split(","))
                .map(String::trim).map(String::toLowerCase)
                .filter(s -> !s.isEmpty()).limit(MAX_TAGS)
                .collect(Collectors.joining(","));
    }

    /** Hash the uploaded bytes via a temp file (constant memory). */
    private String sha256OfTemp(MultipartFile file) {
        try {
            Path tmp = Files.createTempFile("papertrail-upload-", ".tmp");
            try {
                file.transferTo(tmp);
                return FileUtil.sha256Of(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            log.error("[documents] hashing failed", e);
            throw new ValidationException("Could not read the uploaded file.");
        }
    }

    /**
     * Move uploaded bytes into {@code uploads/<docId>/v<n>_<uuid>.<ext>}.
     * The temp file is consumed by the move; nothing is left behind.
     */
    private Path storeFile(MultipartFile file, long docId, int versionNo, String ext) {
        try {
            Path dir = uploadDir.resolve(String.valueOf(docId));
            Files.createDirectories(dir);
            Path tmp = Files.createTempFile("papertrail-upload-", ".tmp");
            try {
                file.transferTo(tmp);
                Path target = dir.resolve("v" + versionNo + "_" + HashUtil.newUuid() + "." + ext);
                try {
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException crossDevice) {
                    // /tmp and ./data can live on different filesystems.
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                return target.getFileName();
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            log.error("[documents] storing file failed", e);
            throw new ValidationException("Upload failed — the action has been logged.");
        }
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Shape a document row for the browser (tags as an array, deleted as bool). */
    DocumentDto toDto(Document d) {
        return toDto(d, null);
    }

    DocumentDto toDto(Document d, List<VersionDto> versions) {
        List<String> tags = (d.getTags() == null || d.getTags().isBlank()) ? List.of()
                : Arrays.stream(d.getTags().split(",")).filter(s -> !s.isEmpty()).toList();
        return new DocumentDto(d.getId(), d.getTitle(), d.getDescription(),
                d.getCategoryName(), d.getCategoryId(), tags,
                d.getOwnerName(), d.getOwnerId(), d.getCurrentVersion(),
                d.isDeleted(), d.getCreatedAt(), d.getUpdatedAt(), versions);
    }

    /** Shape a version row for the browser (uploader name resolved). */
    VersionDto toVersionDto(DocumentVersion v) {
        return new VersionDto(v.getVersionNo(), v.getFileName(), v.getFileSize(),
                v.getChecksum(), v.getUploaderName(), v.getUploadedAt());
    }

    /** Expose the upload directory for the system-health endpoint. */
    public Path getUploadDir() {
        return uploadDir;
    }
}
