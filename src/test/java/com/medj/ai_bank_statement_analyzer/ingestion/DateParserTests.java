package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.DateParser;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.DateParser.DateStyle;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DateParserTests {

    @ParameterizedTest(name = "{0} [{1}] -> {2}")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
            2025-10-14 | DAY_FIRST   | 2025-10-14
            14/10/2025 | DAY_FIRST   | 2025-10-14
            14.10.2025 | DAY_FIRST   | 2025-10-14
            14-10-25   | DAY_FIRST   | 2025-10-14
            1/2/2025   | DAY_FIRST   | 2025-02-01
            10/14/2025 | MONTH_FIRST | 2025-10-14
            2025/10/14 | MONTH_FIRST | 2025-10-14
            """)
    void parses(String raw, DateStyle style, LocalDate expected) {
        assertThat(DateParser.parse(raw, style)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "31/02/2025", "10/14/2025", "2025-13-01", "tomorrow"})
    void rejectsInvalidDayFirstDates(String raw) {
        assertThatThrownBy(() -> DateParser.parse(raw, DateStyle.DAY_FIRST))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
