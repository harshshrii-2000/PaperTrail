package com.papertrail.util;

import com.papertrail.entity.Document;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link DocumentComparators} — the ordering used by the
 * document listing. Pure unit tests: no Spring context, no database.
 */
class DocumentComparatorsTest {

    private static Document doc(String title, String updatedAt) {
        Document d = new Document();
        d.setTitle(title);
        d.setUpdatedAt(updatedAt);
        return d;
    }

    @Test
    void sortsMostRecentlyUpdatedFirst() {
        List<Document> sorted = Stream.of(
                        doc("Old", "2026-09-01T10:00:00Z"),
                        doc("New", "2026-10-02T10:00:00Z"),
                        doc("Mid", "2026-09-15T10:00:00Z"))
                .sorted(DocumentComparators.BY_UPDATED_DESC_THEN_TITLE)
                .toList();
        assertEquals(List.of("New", "Mid", "Old"),
                sorted.stream().map(Document::getTitle).toList());
    }

    @Test
    void sameTimestampFallsBackToTitleCaseInsensitive() {
        List<Document> sorted = Stream.of(
                        doc("banana", "2026-10-01T10:00:00Z"),
                        doc("Apple", "2026-10-01T10:00:00Z"),
                        doc("cherry", "2026-10-01T10:00:00Z"))
                .sorted(DocumentComparators.BY_UPDATED_DESC_THEN_TITLE)
                .toList();
        assertEquals(List.of("Apple", "banana", "cherry"),
                sorted.stream().map(Document::getTitle).toList());
    }

    @Test
    void nullUpdatedAtSortsLast() {
        List<Document> sorted = Stream.of(
                        doc("NoDate", null),
                        doc("Dated", "2026-10-01T10:00:00Z"))
                .sorted(DocumentComparators.BY_UPDATED_DESC_THEN_TITLE)
                .toList();
        assertEquals("Dated", sorted.get(0).getTitle());
        assertEquals("NoDate", sorted.get(1).getTitle());
    }

    @Test
    void orderingIsStableForEqualKeys() {
        Document a = doc("Same", "2026-10-01T10:00:00Z");
        Document b = doc("Same", "2026-10-01T10:00:00Z");
        assertEquals(0, DocumentComparators.BY_UPDATED_DESC_THEN_TITLE.compare(a, b));
    }
}
