package com.example.inventory.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Unit tests for {@link LogSanitizer}: log-injection characters are neutralised and length is capped. */
class LogSanitizerTest {

    @Test
    void replacesControlCharacters() {
        assertThat(LogSanitizer.sanitize("a\r\nINFO fake\tline")).isEqualTo("a__INFO fake_line");
    }

    @Test
    void handlesNullAndTruncates() {
        assertThat(LogSanitizer.sanitize(null)).isEqualTo("null");
        String longValue = "x".repeat(LogSanitizer.MAX_LENGTH + 50);
        assertThat(LogSanitizer.sanitize(longValue)).hasSize(LogSanitizer.MAX_LENGTH + 3).endsWith("...");
    }
}
