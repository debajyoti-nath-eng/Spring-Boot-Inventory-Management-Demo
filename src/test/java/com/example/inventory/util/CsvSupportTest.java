package com.example.inventory.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Plain JUnit 5 tests of {@link CsvSupport}: no Spring context, so they run in milliseconds.
 * {@code @ParameterizedTest} runs one test method once per argument set from {@code @MethodSource}.
 */
class CsvSupportTest {

    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @MethodSource("cells")
    void cellEscapesCommasQuotesAndFormulas(String input, String expected) {
        assertThat(CsvSupport.cell(input)).isEqualTo(expected);
    }

    static Stream<Arguments> cells() {
        return Stream.of(
                Arguments.of("Wireless Mouse", "Wireless Mouse"),
                Arguments.of("Gel Pen (Blue, 10)", "\"Gel Pen (Blue, 10)\""),
                Arguments.of("say \"hi\"", "\"say \"\"hi\"\"\""),
                Arguments.of("=HYPERLINK(1)", "'=HYPERLINK(1)"),
                Arguments.of("+1", "'+1"),
                Arguments.of("-5", "'-5"),
                Arguments.of("@SUM", "'@SUM"));
    }

    @Test
    void nullAndEmptyCells() {
        assertThat(CsvSupport.cell(null)).isEmpty();
        assertThat(CsvSupport.cell("")).isEmpty();
    }

    @Test
    void parsesQuotedFieldsWithCommasAndEscapedQuotes() {
        assertThat(CsvSupport.parseLine("OFF-2100,\"Sticky Notes, yellow\",3.50,40,2"))
                .containsExactly("OFF-2100", "Sticky Notes, yellow", "3.50", "40", "2");
        assertThat(CsvSupport.parseLine("a,\"say \"\"hi\"\"\",")).containsExactly("a", "say \"hi\"", "");
        assertThat(CsvSupport.parseLine(" x , y ")).containsExactly("x", "y");
    }
}
