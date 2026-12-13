package com.ems.common.util;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Minimal, injection-safe CSV writer (RFC 4180 quoting + formula-injection escaping). */
public final class CsvExporter {

    private CsvExporter() {
    }

    public static byte[] toCsv(List<String> headers, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", headers.stream().map(CsvExporter::cell).toList())).append("\r\n");
        for (List<String> row : rows) {
            sb.append(String.join(",", row.stream().map(CsvExporter::cell).toList())).append("\r\n");
        }
        // UTF-8 BOM so Excel opens UTF-8 correctly
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    private static String cell(String value) {
        String v = value == null ? "" : value;
        // Prevent spreadsheet formula injection
        if (!v.isEmpty()) {
            char first = v.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                v = "'" + v;
            }
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return '"' + v.replace("\"", "\"\"") + '"';
        }
        return v;
    }
}
