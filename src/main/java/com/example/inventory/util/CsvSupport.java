package com.example.inventory.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV helpers for the product export/import endpoints (no extra library needed).
 *
 * <p><b>Security: CSV / formula injection (CWE-1236).</b> Spreadsheet programs execute cells starting with
 * {@code = + - @}, TAB or CR as formulas. {@link #cell(String)} prefixes such text with a single quote so an
 * exported product name like {@code =HYPERLINK(...)} is shown as text, not run.</p>
 */
public final class CsvSupport {

    private CsvSupport() {
    }

    /**
     * Formats one text cell: neutralises formulas, then quotes the value if it contains a comma, quote or
     * line break (doubling embedded quotes).
     *
     * @param value cell text, may be {@code null}
     * @return the escaped cell ({@code ""} for {@code null})
     */
    public static String cell(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    /**
     * Splits one CSV line into fields, honouring double-quoted fields with embedded commas and {@code ""}.
     *
     * @param line one line without the line terminator
     * @return the fields, trimmed
     */
    public static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString().trim());
        return fields;
    }
}
