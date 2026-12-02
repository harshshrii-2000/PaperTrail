package com.papertrail.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link CsvUtil} — the RFC-4180 CSV writer behind the
 * auditor's CSV export. Pure unit tests: no Spring context, no database.
 */
class CsvUtilTest {

    @Test
    void quoteDoublesEmbeddedQuotes() {
        assertEquals("\"plain\"", CsvUtil.quote("plain"));
        assertEquals("\"say \"\"hi\"\"\"", CsvUtil.quote("say \"hi\""));
        assertEquals("\"\"", CsvUtil.quote(null), "null becomes an empty field");
        assertEquals("\"\"", CsvUtil.quote(""));
        assertEquals("\"a,b\"", CsvUtil.quote("a,b"), "commas stay inside the quotes");
    }

    @Test
    void buildJoinsHeaderAndRowsWithLf() {
        String csv = CsvUtil.build(
                List.of("id", "actor", "action"),
                List.of(List.of(1, "Ada Admin", "DOCUMENT_UPLOADED"),
                        List.of(2, "Ravi Auditor", "DOCUMENT_VIEWED")));
        assertEquals("\"id\",\"actor\",\"action\"\n"
                        + "\"1\",\"Ada Admin\",\"DOCUMENT_UPLOADED\"\n"
                        + "\"2\",\"Ravi Auditor\",\"DOCUMENT_VIEWED\"",
                csv);
    }

    @Test
    void buildWithNoRowsIsHeaderOnly() {
        assertEquals("\"id\",\"action\"", CsvUtil.build(List.of("id", "action"), List.of()));
    }

    @Test
    void buildEscapesQuotesInsideCellsExactly() {
        String csv = CsvUtil.build(List.of("details"),
                List.of(List.of("{\"version\":1}")));
        // {"version":1} → "{""version"":1}" (inner quotes doubled, field quoted)
        assertEquals("\"details\"\n\"{\"\"version\"\":1}\"", csv);
    }
}
