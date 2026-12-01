package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Parses dates from strings to LocalDate. */
public final class DateParser {

    public enum DateStyle {
        DAY_FIRST,
        MONTH_FIRST
    }

    // STRICT resolver needs "uuuu" (not "yyyy") and rejects impossible dates such as 31/02
    private static final List<DateTimeFormatter> ISO = formatters("uuuu-MM-dd", "uuuu/MM/dd");
    private static final List<DateTimeFormatter> DAY_FIRST =
            formatters("d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "d/M/uu", "d-M-uu", "d.M.uu");
    private static final List<DateTimeFormatter> MONTH_FIRST =
            formatters("M/d/uuuu", "M-d-uuuu", "M/d/uu");

    private DateParser() {}

    public static LocalDate parse(String raw, DateStyle style) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("date is empty");
        }
        String s = raw.strip();
        List<DateTimeFormatter> candidates = new ArrayList<>(ISO);
        candidates.addAll(style == DateStyle.DAY_FIRST ? DAY_FIRST : MONTH_FIRST);
        for (DateTimeFormatter formatter : candidates) {
            try {
                return LocalDate.parse(s, formatter);
            } catch (DateTimeParseException ignored) {
                // try the next pattern
            }
        }
        throw new IllegalArgumentException("unrecognized date: " + raw);
    }

    // Returns a list of formatters with strict resolver style, for the given patterns.
    private static List<DateTimeFormatter> formatters(String... patterns) {
        return Arrays.stream(patterns)
                .map(p -> DateTimeFormatter.ofPattern(p).withResolverStyle(ResolverStyle.STRICT))
                .toList();
    }
}
