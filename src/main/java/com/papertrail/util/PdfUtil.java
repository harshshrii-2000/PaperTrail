package com.papertrail.util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds a minimal, valid one-page PDF in memory — a direct port of the
 * reference implementation's seed generator, so demo downloads open in any
 * PDF reader and carry true SHA-256 checksums.
 */
public final class PdfUtil {

    private PdfUtil() {
    }

    private static String escPdf(String s) {
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    /**
     * Generate a one-page PDF naming the document, version, and file.
     *
     * @param title     document title, printed on the page
     * @param versionNo version number, printed on the page
     * @param fileName  file name, printed on the page
     * @return raw PDF bytes (ISO-8859-1)
     */
    public static byte[] seedPdf(String title, int versionNo, String fileName) {
        List<String> lines = List.of(
                "PaperTrail — demo document", "",
                title + "  ·  version " + versionNo, "",
                "This sample file was generated for the PaperTrail demo workspace.",
                "Every version is sealed with a SHA-256 fingerprint and recorded",
                "in the append-only audit trail.", "",
                "File: " + fileName);

        int y = 720;
        StringBuilder stream = new StringBuilder();
        for (String line : lines) {
            if (stream.length() > 0) stream.append('\n');
            stream.append("BT /F1 18 Tf 72 ").append(y)
                    .append(" Td (").append(escPdf(line)).append(") Tj ET");
            y -= 30;
        }
        String streamStr = stream.toString();

        List<String> objs = new ArrayList<>();
        objs.add(null); // 1-based
        objs.add("<< /Type /Catalog /Pages 2 0 R >>");
        objs.add("<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
        objs.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R " +
                "/Resources << /Font << /F1 5 0 R >> >> >>");
        objs.add("<< /Length " + streamStr.getBytes(StandardCharsets.ISO_8859_1).length + " >>\n" +
                "stream\n" + streamStr + "\nendstream");
        objs.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");

        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        offsets.add(0);
        for (int i = 1; i <= 5; i++) {
            offsets.add(pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length);
            pdf.append(i).append(" 0 obj\n").append(objs.get(i)).append("\nendobj\n");
        }
        int xrefPos = pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length;
        pdf.append("xref\n0 6\n0000000000 65535 f \n");
        for (int i = 1; i <= 5; i++) {
            pdf.append(String.format("%010d 00000 n \n", offsets.get(i)));
        }
        pdf.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n")
                .append(xrefPos).append("\n%%EOF");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }
}
