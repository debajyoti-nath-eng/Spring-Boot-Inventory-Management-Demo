package com.example.inventory.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.inventory.exception.PreconditionFailedException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit tests for {@link ETags}, using JUnit 5 <b>parameterized tests</b>.
 */
class ETagsTest {

    @ParameterizedTest
    @CsvSource({"'\"3\"', 3", "'W/\"7\"', 7", "' \"12\" ', 12"})
    void parsesIfMatch(String header, long expected) {
        assertThat(ETags.parseIfMatch(header)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"*", "  "})
    void noPreconditionMeansNull(String header) {
        assertThat(ETags.parseIfMatch(header)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"abc\"", "W/\"1.5\""})
    void rejectsForeignETags(String header) {
        assertThatThrownBy(() -> ETags.parseIfMatch(header)).isInstanceOf(PreconditionFailedException.class);
    }

    @ParameterizedTest
    @CsvSource({"'\"3\"', true", "'W/\"3\"', true", "'\"1\", \"3\"', true", "'*', true", "'\"4\"', false"})
    void ifNoneMatch(String header, boolean expected) {
        assertThat(ETags.matches(header, 3L)).isEqualTo(expected);
    }

    @org.junit.jupiter.api.Test
    void missingIfNoneMatchNeverMatches() {
        assertThat(ETags.matches(null, 3L)).isFalse();
        assertThat(ETags.of(3L)).isEqualTo("\"3\"");
    }

    @org.junit.jupiter.api.Test
    void checkIfMatchAcceptsCurrentOrMissingAndRejectsStale() {
        ETags.checkIfMatch(null, 3L);
        ETags.checkIfMatch("\"3\"", 3L);
        assertThatThrownBy(() -> ETags.checkIfMatch("\"2\"", 3L))
                .isInstanceOf(PreconditionFailedException.class)
                .hasMessageContaining("does not match current version 3");
    }
}
