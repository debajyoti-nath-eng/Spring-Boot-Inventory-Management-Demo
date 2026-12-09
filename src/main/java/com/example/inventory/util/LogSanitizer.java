package com.example.inventory.util;

/**
 * <b>Safe logging helper</b> (prevents log injection / log forging, CWE-117).
 *
 * <p>Any value that came from a client (headers, query parameters, body fields) is passed through
 * {@link #sanitize(String)} before it is logged: carriage returns, line feeds and other control
 * characters are replaced, so an attacker cannot start a fake log line, and the value is truncated so it
 * cannot flood the log.</p>
 */
public final class LogSanitizer {

    /** Longest value written to the log. */
    static final int MAX_LENGTH = 200;

    private LogSanitizer() {
    }

    /**
     * @param value untrusted value, may be {@code null}
     * @return a single-line, length-limited copy ({@code "null"} for {@code null})
     */
    public static String sanitize(String value) {
        if (value == null) {
            return "null";
        }
        String limited = value.length() > MAX_LENGTH ? value.substring(0, MAX_LENGTH) + "..." : value;
        StringBuilder sb = new StringBuilder(limited.length());
        for (char c : limited.toCharArray()) {
            sb.append(Character.isISOControl(c) ? '_' : c);
        }
        return sb.toString();
    }
}
