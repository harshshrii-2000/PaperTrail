package com.papertrail.servlet;

import com.papertrail.entity.User;
import com.papertrail.enums.Permission;
import com.papertrail.exception.PaperTrailException;
import com.papertrail.service.AuditorService;
import com.papertrail.service.AuthService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.io.Serial;
import java.nio.charset.StandardCharsets;

/**
 * Raw-Servlet CSV export: {@code GET /servlet/audit-export}.
 *
 * <p>A second hand-written {@link HttpServlet} alongside
 * {@link DownloadServlet}: it requires the {@code audit:view} permission
 * (auditor role), then streams the workspace audit trail as a CSV file using
 * the same CSV-building logic as the REST export endpoint. Unauthenticated or
 * unauthorized callers get a JSON 401/403 instead of the file.
 */
@WebServlet(urlPatterns = "/servlet/audit-export", name = "auditExportServlet")
public class AuditExportServlet extends HttpServlet {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        AuthService auth = bean(AuthService.class);
        final User user;
        try {
            user = auth.requirePermission(req, Permission.AUDIT_VIEW.code());
        } catch (PaperTrailException denied) {
            DownloadServlet.writeError(resp, denied.getStatus().value(), denied.getMessage());
            return;
        }

        AuditorService auditor = bean(AuditorService.class);
        byte[] csv = auditor.exportCsv(user).getBytes(StandardCharsets.UTF_8);
        resp.setContentType("text/csv");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentLength(csv.length);
        resp.setHeader("Content-Disposition",
                "attachment; filename=\"" + auditor.exportFileName() + "\"");
        resp.getOutputStream().write(csv);
    }

    /** Classic servlet-to-Spring bridge: fetch a bean from the root context. */
    private <T> T bean(Class<T> type) {
        return WebApplicationContextUtils
                .getRequiredWebApplicationContext(getServletContext())
                .getBean(type);
    }
}
