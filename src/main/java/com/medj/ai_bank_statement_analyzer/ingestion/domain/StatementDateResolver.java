package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.time.DateTimeException;
import java.time.LocalDate;

/**
 * Resolves the year of a statement date printed as "dd/mm". The year is not printed on each row, so
 * it is taken from the statement period. This also handles periods that cross a year end (for
 * example 15/12 to 14/01).
 */
public final class StatementDateResolver {

    private StatementDateResolver() {}

    public static LocalDate resolve(String dayMonth, LocalDate start, LocalDate end) {
        String[] parts = dayMonth.split("/");
        int day = Integer.parseInt(parts[0]);
        int month = Integer.parseInt(parts[1]);
        for (int year = start.getYear(); year <= end.getYear(); year++) {
            try {
                LocalDate candidate = LocalDate.of(year, month, day);
                if (!candidate.isBefore(start) && !candidate.isAfter(end)) {
                    return candidate;
                }
            } catch (DateTimeException ignored) {
                // impossible date in that year, try the next one
            }
        }
        throw new IllegalArgumentException("date outside the statement period");
    }
}
