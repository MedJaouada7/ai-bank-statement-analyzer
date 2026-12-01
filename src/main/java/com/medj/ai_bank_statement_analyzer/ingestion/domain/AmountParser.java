package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Parses monetary amounts from strings to BigDecimal. */
public final class AmountParser {

    public enum DecimalStyle {
        COMMA,
        DOT,
        AUTO
    }

    private static final Pattern CURRENCY = Pattern.compile("(?i)EUR|USD|[€$]");
    private static final Pattern BLANKS = Pattern.compile("[\\s\\u00A0\\u2007\\u2009\\u202F']");

    private AmountParser() {}

    public static BigDecimal parse(String raw, DecimalStyle style) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("amount is empty");
        }
        String s = BLANKS.matcher(CURRENCY.matcher(raw).replaceAll("")).replaceAll("");
        boolean negative = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true;
            s = s.substring(1, s.length() - 1);
        }
        if (s.endsWith("-")) {
            negative = true;
            s = s.substring(0, s.length() - 1);
        }
        if (s.startsWith("-") || s.startsWith("\u2212")) {
            negative = true;
            s = s.substring(1);
        } else if (s.startsWith("+")) {
            s = s.substring(1);
        }
        if (s.isEmpty() || !s.matches("[0-9.,]+")) {
            throw new IllegalArgumentException("not a valid amount: " + raw);
        }

        char decimal = decimalSeparator(s, style, raw);
        String integerPart = s;
        String fraction = "";
        if (decimal != 0 && s.indexOf(decimal) >= 0) {
            int at = s.lastIndexOf(decimal);
            integerPart = s.substring(0, at);
            fraction = s.substring(at + 1);
        }
        char thousands =
                decimal == ',' ? '.' : decimal == '.' ? ',' : (s.indexOf('.') >= 0 ? '.' : ',');
        if (integerPart.indexOf(thousands) >= 0) {
            String sep = Pattern.quote(String.valueOf(thousands));
            if (!integerPart.matches("\\d{1,3}(" + sep + "\\d{3})+")) {
                throw new IllegalArgumentException("invalid digit grouping: " + raw);
            }
            integerPart = integerPart.replace(String.valueOf(thousands), "");
        }
        if (!integerPart.matches("\\d*")
                || !fraction.matches("\\d*")
                || (integerPart.isEmpty() && fraction.isEmpty())) {
            throw new IllegalArgumentException("not a valid amount: " + raw);
        }
        BigDecimal value =
                new BigDecimal(
                        (integerPart.isEmpty() ? "0" : integerPart)
                                + (fraction.isEmpty() ? "" : "." + fraction));
        return negative ? value.negate() : value;
    }

    private static char decimalSeparator(String s, DecimalStyle style, String raw) {
        switch (style) {
            case COMMA:
                return ',';
            case DOT:
                return '.';
            default:
                break;
        }
        int dots = (int) s.chars().filter(c -> c == '.').count();
        int commas = (int) s.chars().filter(c -> c == ',').count();
        if (dots > 0 && commas > 0) {
            return s.lastIndexOf('.') > s.lastIndexOf(',') ? '.' : ',';
        }
        if (dots + commas == 0 || dots > 1 || commas > 1) {
            return 0;
        }
        char sep = dots == 1 ? '.' : ',';
        if (s.length() - s.indexOf(sep) - 1 == 3) {
            throw new IllegalArgumentException(
                    "ambiguous amount, set the decimal separator: " + raw);
        }
        return sep;
    }
}
