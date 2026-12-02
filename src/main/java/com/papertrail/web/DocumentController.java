package com.papertrail.web;

import com.papertrail.dto.ApiResponse;
import com.papertrail.dto.DocumentDto;
import com.papertrail.dto.PageResult;
import com.papertrail.dto.Requests;
import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.service.AuthService;
import com.papertrail.service.DocumentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * {@code /api/documents} — document CRUD, versioning, search, downloads.
 * Every endpoint enforces its permission server-side and is workspace-scoped.
 */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final AuthService auth;
    private final DocumentService documents;

    public DocumentController(AuthService auth, DocumentService documents) {
        this.auth = auth;
        this.documents = documents;
    }

    /**
     * GET /api/documents — filtered, paged search.
     * Supports q, category, tag, mine, page, size (+ admin includeDeleted).
     */
    @GetMapping
    public PageResult<DocumentDto> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String mine,
            @RequestParam(name = "includeDeleted", required = false) String includeDeleted,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_SEARCH.code());
        return documents.search(user, q, category, tag,
                "true".equals(mine), "true".equals(includeDeleted),
                Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    /**
     * POST /api/documents — multipart upload. A version-1 document row is
     * created atomically with the stored file; duplicate bytes → 409.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDto> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @RequestParam(required = false) String tags,
            HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_CREATE.code());
        return ResponseEntity.status(201)
                .body(documents.create(user, file, title, description, categoryId, tags,
                        auth.clientIp(req)));
    }

    /**
     * GET /api/documents/{id} — full document incl. version list; logged as a VIEW.
     */
    @GetMapping("/{id}")
    public DocumentDto get(@PathVariable long id, HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_VIEW.code());
        return documents.get(user, id, auth.clientIp(req));
    }

    /**
     * PATCH /api/documents/{id} — title/description/category/tags only
     * (versions are immutable; pass category_id=null to clear).
     */
    @PatchMapping("/{id}")
    public DocumentDto patch(@PathVariable long id,
                             @RequestBody(required = false) Requests.DocumentPatchRequest body,
                             HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_EDIT.code());
        String title = body == null ? null : body.title();
        String description = body == null ? null : body.description();
        Long categoryId = body == null ? null : body.category_id();
        boolean clearCategory = body != null && categoryId == null;
        String tags = body == null ? null : body.tags();
        return documents.updateMetadata(user, id, title, description, categoryId, tags,
                clearCategory, auth.clientIp(req));
    }

    /**
     * GET /api/documents/{id}/versions — version list only.
     * Unlike detail, this does NOT log an access record.
     */
    @GetMapping("/{id}/versions")
    public java.util.Map<String, Object> versions(@PathVariable long id,
                                                  HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_VIEW.code());
        return java.util.Map.of("versions", documents.listVersions(user, id));
    }

    /** DELETE /api/documents/{id} — soft delete. */
    @DeleteMapping("/{id}")
    public ApiResponse<?> delete(@PathVariable long id, HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_DELETE.code());
        documents.softDelete(user, id, auth.clientIp(req));
        return ApiResponse.success();
    }

    /** POST /api/documents/{id}/restore — undo a soft delete. */
    @PostMapping("/{id}/restore")
    public DocumentDto restore(@PathVariable long id, HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_DELETE.code());
        return documents.restore(user, id, auth.clientIp(req));
    }

    /**
     * POST /api/documents/{id}/versions — append an immutable version
     * (multipart; v1 bytes are never modified).
     */
    @PostMapping(value = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDto> addVersion(@PathVariable long id,
                                                  @RequestPart("file") MultipartFile file,
                                                  HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_VERSION.code());
        return ResponseEntity.status(201)
                .body(documents.addVersion(user, id, file, auth.clientIp(req)));
    }

    /**
     * GET /api/documents/{id}/download[?v=n] — stream one version's bytes;
     * logged as a DOWNLOAD access record.
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable long id,
                                             @RequestParam(required = false) Integer v,
                                             HttpServletRequest req) {
        User user = auth.requirePermission(req, Permission.DOCUMENT_DOWNLOAD.code());
        DocumentService.Download dl = documents.download(user, id, v, auth.clientIp(req));
        String ascii = dl.fileName().replaceAll("[^\\x20-\\x7E]", "_");
        ContentDisposition cd = ContentDisposition.attachment()
                .filename(URLEncoder.encode(ascii, StandardCharsets.UTF_8)
                        .replace("+", "%20"))
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .body(dl.resource());
    }
}
