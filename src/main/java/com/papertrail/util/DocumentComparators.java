package com.papertrail.util;

import com.papertrail.entity.Document;

import java.util.Comparator;

/**
 * Reusable document orderings (Comparator chains).
 *
 * <p>The listing sorts by {@code updatedAt} descending (most recently touched
 * first) with the title as a case-insensitive tie-breaker, so documents
 * edited in the same second still appear in a stable, human-friendly order.
 * {@code updatedAt} is an ISO-8601 string, which sorts lexicographically the
 * same as chronologically.
 */
public final class DocumentComparators {

    private DocumentComparators() {
    }

    /** Most-recently-updated first, then title A–Z (case-insensitive). */
    public static final Comparator<Document> BY_UPDATED_DESC_THEN_TITLE =
            Comparator.comparing(Document::getUpdatedAt,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Document::getTitle,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
}
