package com.papertrail.util;

import java.util.List;

/**
 * RFC-4180 CSV generation for the audit-trail export.
 */
public final class CsvUtil {

    private CsvUtil() {
    }

    /**
     * Quote one CSV field (double any embedded quotes).
     *
     * @param value the raw value (null becomes "")
     * @return the quoted field
     */
    public static String quote(Object value) {
        String s = value == null ? "" : String.valueOf(value);
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    /**
     * Build a CSV document from a header and rows.
     *
     * @param header column names
     * @param rows   one list of cell values per row
     * @return the CSV text (LF line endings)
     */
    public static String build(List<String> header, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", header.stream().map(CsvUtil::quote).toList()));
        for (List<Object> row : rows) {
            sb.append('\n');
            sb.append(String.join(",", row.stream().map(CsvUtil::quote).toList()));
        }
        return sb.toString();
    }
}
