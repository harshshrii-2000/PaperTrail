package com.papertrail.dto;

import com.papertrail.entity.Document;
import com.papertrail.entity.DocumentVersion;

import java.util.List;

/**
 * A document together with all of its versions, materialized by
 * {@link com.papertrail.dao.DocumentDao#findDocumentWithVersions(long, boolean)}
 * from a SINGLE joined SQL query (document + versions + uploader names) via a
 * {@code ResultSetExtractor} — one round-trip instead of 1+N.
 */
public record DocumentDetail(Document document, List<DocumentVersion> versions) {
}
