package com.papertrail.servlet;

import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.exception.PaperTrailException;
import com.papertrail.service.AuthService;
import com.papertrail.service.DocumentService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serial;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Raw-Servlet file download: {@code GET /servlet/download?doc=<id>[&v=<n>]}.
 *
 * <p>This is a hand-written {@link HttpServlet} (registered with
 * {@code @WebServlet}, not a Spring {@code @RestController}) that performs
 * the same authenticated, RBAC-checked, audited download as
 * {@code /api/documents/{id}/download}: it resolves the session (cookie or
 * Bearer), requires {@code document:download}, streams the version's bytes
 * with {@code Content-Type} + {@code Content-Disposition}, and answers 401 /
 * 403 / 404 as JSON when the caller is unauthenticated, unauthorized, or the
 * file is missing.
 *
 * <p>Spring beans are looked up from the root
 * {@code WebApplicationContext} — the classic servlet-to-Spring bridge —
 * so the servlet reuses the exact same service/DAO layer as the REST API.
 */
@WebServlet(urlPatterns = "/servlet/download", name = "downloadServlet")
public class DownloadServlet extends HttpServlet {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Extension → MIME for the common upload types. */
    private static final Map<String, String> MIME = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("md", "text/markdown"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"));

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        long docId;
        try {
            docId = Long.parseLong(req.getParameter("doc"));
        } catch (NumberFormatException | NullPointerException bad) {
            writeError(resp, 400, "Missing or invalid 'doc' parameter.");
            return;
        }
        Integer version = null;
        String vParam = req.getParameter("v");
        if (vParam != null && !vParam.isBlank()) {
            try {
                version = Integer.parseInt(vParam);
            } catch (NumberFormatException bad) {
                writeError(resp, 400, "Invalid 'v' parameter.");
                return;
            }
        }

        AuthService auth = bean(AuthService.class);
        final User user;
        try {
            // 401 when unauthenticated, 403 (audited) when lacking the permission.
            user = auth.requirePermission(req, Permission.DOCUMENT_DOWNLOAD.code());
        } catch (PaperTrailException denied) {
            writeError(resp, denied.getStatus().value(), denied.getMessage());
            return;
        }

        DocumentService documents = bean(DocumentService.class);
        final DocumentService.Download dl;
        try {
            dl = documents.download(user, docId, version, auth.clientIp(req));
        } catch (PaperTrailException missing) {
            writeError(resp, missing.getStatus().value(), missing.getMessage());
            return;
        }

        String fileName = dl.fileName();
        resp.setContentType(mimeFor(fileName));
        String ascii = fileName.replaceAll("[^\\x20-\\x7E]", "_");
        resp.setHeader("Content-Disposition", "attachment; filename=\""
                + URLEncoder.encode(ascii, StandardCharsets.UTF_8).replace("+", "%20") + "\"");
        try (InputStream in = dl.resource().getInputStream()) {
            in.transferTo(resp.getOutputStream());
        }
    }

    /** Minimal JSON error body (same {"error": ...} contract as the REST API). */
    static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String safe = message == null ? "" : message
                .replace("\\", "\\\\").replace("\"", "\\\"");
        resp.getWriter().write("{\"error\":\"" + safe + "\"}");
    }

    private static String mimeFor(String fileName) {
        int i = fileName == null ? -1 : fileName.lastIndexOf('.');
        String ext = i < 0 ? "" : fileName.substring(i + 1).toLowerCase();
        return MIME.getOrDefault(ext, "application/octet-stream");
    }

    /** Classic servlet-to-Spring bridge: fetch a bean from the root context. */
    private <T> T bean(Class<T> type) {
        return WebApplicationContextUtils
                .getRequiredWebApplicationContext(getServletContext())
                .getBean(type);
    }
}
