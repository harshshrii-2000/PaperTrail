package com.papertrail.service;

import com.papertrail.dto.PageResult;
import com.papertrail.entity.AuditEvent;
import com.papertrail.entity.User;

import java.util.Map;

/** Read-only auditor surface: trail, access log, KPIs, timelines, CSV export. */
public interface AuditorService {

    PageResult<AuditEvent> events(User auditor, String actor, String action, String entityType,
                                  Long entityId, String from, String to, int page, int size);

    PageResult<AuditEvent> access(User auditor, Long documentId, String actor, String type,
                                  int page, int size);

    Map<String, Object> kpis(User auditor);

    Map<String, Object> documentTimeline(User auditor, long documentId);

    /** CSV text of the audit trail (up to 5000 newest events). */
    String exportCsv(User auditor);

    /** Suggested download file name for the CSV export. */
    String exportFileName();
}
