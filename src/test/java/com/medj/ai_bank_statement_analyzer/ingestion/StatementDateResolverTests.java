package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementDateResolver;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Covers year resolution, including a period that crosses a year end and dates outside the period.
 */
class StatementDateResolverTests {

    // A period that crosses a year end
    private static final LocalDate START = LocalDate.of(2025, 12, 15);
    private static final LocalDate END = LocalDate.of(2026, 1, 14);

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "20/12, 2025-12-20", // December belongs to the first year
        "05/01, 2026-01-05", // January belongs to the second year
        "15/12, 2025-12-15", // first day of the period is included
        "14/01, 2026-01-14" // last day of the period is included
    })
    void resolvesTheYearFromThePeriod(String dayMonth, LocalDate expected) {
        assertThat(StatementDateResolver.resolve(dayMonth, START, END)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} is rejected")
    @ValueSource(
            strings = {
                "30/11", // before the period, in either year
                "31/02", // impossible date
                "14/12", // the day before the period starts
                "15/01" // the day after the period ends
            })
    void rejectsDatesOutsideThePeriodOrImpossibleDates(String dayMonth) {
        assertThatThrownBy(() -> StatementDateResolver.resolve(dayMonth, START, END))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolvesDatesWhenThePeriodStaysInOneYear() {
        LocalDate start = LocalDate.of(2025, 10, 1);
        LocalDate end = LocalDate.of(2025, 10, 31);

        assertThat(StatementDateResolver.resolve("14/10", start, end))
                .isEqualTo(LocalDate.of(2025, 10, 14));
    }
}
