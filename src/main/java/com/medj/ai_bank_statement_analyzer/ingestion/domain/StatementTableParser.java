package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.AmountParser.DecimalStyle;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.DateParser.DateStyle;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Rebuilds a bank statement from the words of a text-based PDF and their positions.
 *
 * <p>Words are grouped into rows by their y position. Column boundaries come from the table header
 * found on each page, and amounts go to the debit or credit column by their right edge, because
 * they are right-aligned. Neighbouring fragments such as "1" and "234,56" are merged into one
 * amount, and a row without a date continues the previous description. Rows that cannot be
 * interpreted are reported as issues and never guessed. Issues contain no statement text.
 */
public final class StatementTableParser {

    private static final float ROW_TOLERANCE = 2f; // same row if y differs by at most this
    private static final float EDGE_TOLERANCE = 3f; // column edges
    private static final float MAX_FRAGMENT_GAP = 4.5f; // "1" + "234,56" are one amount
    private static final float AMOUNT_REGION_MARGIN = 70f; // amounts start left of the Débit header
    private static final float FOOTER_START = 0.93f; // bottom 7% of the page is footer
    private static final Pattern DAY_MONTH = Pattern.compile("^\\d{1,2}/\\d{1,2}$");
    private static final Pattern AMOUNT_FRAGMENT = Pattern.compile("^\\d[\\d.,]*$");
    private static final Pattern PERIOD =
            Pattern.compile("du (\\d{1,2}/\\d{1,2}/\\d{4}) au (\\d{1,2}/\\d{1,2}/\\d{4})");

    /** Words that share a y position on one page, sorted left to right. */
    private record Row(int page, float y, List<Word> words) {}

    /** Column boundaries read from the table header of one page. */
    private record Columns(float labelX, float amountStart, float debitRight, float creditRight) {}

    /** An amount text merged from its fragments, with its right edge. */
    private record Amount(String text, float right) {}

    /** An amount assigned to the debit or credit column. Debits become negative. */
    private record ColumnAmount(boolean debit, BigDecimal magnitude) {
        BigDecimal signed() {
            return debit ? magnitude.negate() : magnitude;
        }
    }

    /** A transaction being built. Wrapped lines are appended to its description. */
    private static final class Draft {
        final LocalDate date;
        final BigDecimal amount;
        final StringBuilder description;

        Draft(LocalDate date, BigDecimal amount, String description) {
            this.date = date;
            this.amount = amount;
            this.description = new StringBuilder(description);
        }
    }

    /** Mutable state of one parse run: period, balances, drafts, issues and columns per page. */
    private static final class State {
        LocalDate periodStart, periodEnd;
        BigDecimal opening, closing, totalDebits, totalCredits;
        boolean lastWasTransaction, closed;
        final List<Draft> drafts = new ArrayList<>();
        final List<ParseIssue> issues = new ArrayList<>();
        final Map<Integer, Columns> columns = new HashMap<>();
    }

    private final StatementLayoutProfile profile;

    public StatementTableParser(StatementLayoutProfile profile) {
        this.profile = profile;
    }

    public ParsedStatement parse(ExtractedPdf pdf) {
        List<Row> rows = groupIntoRows(pdf.words());
        State s = new State();
        findPeriod(rows, s);
        for (Row row : rows) {
            float pageHeight = pdf.pageHeights().getOrDefault(row.page(), 842f);
            if (row.y() > pageHeight * FOOTER_START) {
                continue;
            }
            Columns columns = s.columns.get(row.page());
            if (columns == null) { // rows above the header are page preamble
                Columns header = detectHeader(row);
                if (header != null) {
                    s.columns.put(row.page(), header);
                }
                continue;
            }
            handleRow(row, columns, s);
        }
        if (s.opening == null) s.issues.add(new ParseIssue(1, 0, "Opening balance not found"));
        if (s.closing == null) s.issues.add(new ParseIssue(1, 0, "Closing balance not found"));
        List<ParsedTransaction> transactions =
                s.drafts.stream()
                        .map(d -> new ParsedTransaction(d.date, d.amount, d.description.toString()))
                        .toList();
        return new ParsedStatement(
                s.periodStart,
                s.periodEnd,
                s.opening,
                s.closing,
                s.totalDebits,
                s.totalCredits,
                transactions,
                List.copyOf(s.issues));
    }

    private void handleRow(Row row, Columns c, State s) {
        if (s.closed) {
            return; // legal notes after the closing balance
        }
        int page = row.page();
        int y = Math.round(row.y());
        List<Word> amountWords = new ArrayList<>();
        List<Word> dateWords = new ArrayList<>();
        List<Word> labelWords = new ArrayList<>();
        for (Word w : row.words()) {
            if (w.x() >= c.amountStart() && AMOUNT_FRAGMENT.matcher(w.text()).matches()) {
                amountWords.add(w);
            } else if (w.x() < c.labelX() - EDGE_TOLERANCE) {
                dateWords.add(w);
            } else {
                labelWords.add(w);
            }
        }
        List<ColumnAmount> amounts = new ArrayList<>();
        try {
            for (Amount a : mergeFragments(amountWords)) {
                amounts.add(toColumnAmount(a, c));
            }
        } catch (IllegalArgumentException e) {
            s.issues.add(new ParseIssue(page, y, "Unreadable amount"));
            return;
        }
        String rawLabel = text(labelWords);
        String label = canonical(rawLabel);

        if (label.startsWith(profile.carryPrefix())) {
            s.lastWasTransaction = false;
        } else if (label.startsWith(profile.openingPrefix())) {
            s.opening = singleSigned(amounts, page, y, s, "opening balance");
            s.lastWasTransaction = false;
        } else if (label.startsWith(profile.closingPrefix())) {
            s.closing = singleSigned(amounts, page, y, s, "closing balance");
            s.lastWasTransaction = false;
            s.closed = true;
        } else if (label.startsWith(profile.totalsPrefix())) {
            for (ColumnAmount a : amounts) {
                if (a.debit()) s.totalDebits = a.magnitude();
                else s.totalCredits = a.magnitude();
            }
            s.lastWasTransaction = false;
        } else {
            Word dateWord =
                    dateWords.stream()
                            .filter(w -> DAY_MONTH.matcher(w.text()).matches())
                            .findFirst()
                            .orElse(null);
            if (dateWord != null) {
                addTransaction(dateWord, rawLabel, amounts, page, y, s);
            } else if (!rawLabel.isBlank()
                    && amounts.isEmpty()
                    && dateWords.isEmpty()
                    && s.lastWasTransaction) {
                s.drafts
                        .get(s.drafts.size() - 1)
                        .description
                        .append(' ')
                        .append(rawLabel); // wrapped line
            } else {
                s.issues.add(new ParseIssue(page, y, "Unrecognized row"));
                s.lastWasTransaction = false;
            }
        }
    }

    private void addTransaction(
            Word dateWord, String label, List<ColumnAmount> amounts, int page, int y, State s) {
        s.lastWasTransaction = false;
        if (s.periodStart == null) {
            return; // the missing period is already reported
        }
        if (amounts.size() != 1 || label.isBlank()) {
            s.issues.add(
                    new ParseIssue(
                            page, y, "A transaction needs a description and exactly one amount"));
            return;
        }
        try {
            LocalDate date =
                    StatementDateResolver.resolve(dateWord.text(), s.periodStart, s.periodEnd);
            s.drafts.add(new Draft(date, amounts.get(0).signed(), label));
            s.lastWasTransaction = true;
        } catch (IllegalArgumentException e) {
            s.issues.add(new ParseIssue(page, y, "Date outside the statement period"));
        }
    }

    private static BigDecimal singleSigned(
            List<ColumnAmount> amounts, int page, int y, State s, String what) {
        if (amounts.size() != 1) {
            s.issues.add(new ParseIssue(page, y, "Expected one amount for the " + what));
            return null;
        }
        return amounts.get(0).signed();
    }

    private static ColumnAmount toColumnAmount(Amount a, Columns c) {
        BigDecimal magnitude = AmountParser.parse(a.text(), DecimalStyle.COMMA).abs();
        if (Math.abs(a.right() - c.debitRight()) <= EDGE_TOLERANCE)
            return new ColumnAmount(true, magnitude);
        if (Math.abs(a.right() - c.creditRight()) <= EDGE_TOLERANCE)
            return new ColumnAmount(false, magnitude);
        throw new IllegalArgumentException("amount outside the debit and credit columns");
    }

    /**
     * Merges neighbouring fragments of one amount ("1" + "234,56"). Amounts are right-aligned, so
     * the right edge decides the column.
     */
    private static List<Amount> mergeFragments(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparing(Word::x));
        List<Amount> result = new ArrayList<>();
        StringBuilder text = null;
        Word previous = null;
        for (Word w : sorted) {
            if (previous != null && w.x() - previous.xEnd() <= MAX_FRAGMENT_GAP) {
                text.append(' ').append(w.text());
            } else {
                if (previous != null) result.add(new Amount(text.toString(), previous.xEnd()));
                text = new StringBuilder(w.text());
            }
            previous = w;
        }
        if (previous != null) result.add(new Amount(text.toString(), previous.xEnd()));
        return result;
    }

    private Columns detectHeader(Row row) {
        Word label = find(row, profile.labelHeaders());
        Word debit = find(row, profile.debitHeaders());
        Word credit = find(row, profile.creditHeaders());
        if (find(row, profile.dateHeaders()) == null
                || label == null
                || debit == null
                || credit == null) {
            return null;
        }
        return new Columns(
                label.x(), debit.x() - AMOUNT_REGION_MARGIN, debit.xEnd(), credit.xEnd());
    }

    private static Word find(Row row, Set<String> names) {
        return row.words().stream()
                .filter(w -> names.contains(canonical(w.text())))
                .findFirst()
                .orElse(null);
    }

    private static void findPeriod(List<Row> rows, State s) {
        for (Row row : rows) {
            Matcher m = PERIOD.matcher(text(row.words()));
            if (m.find()) {
                try {
                    s.periodStart = DateParser.parse(m.group(1), DateStyle.DAY_FIRST);
                    s.periodEnd = DateParser.parse(m.group(2), DateStyle.DAY_FIRST);
                    return;
                } catch (IllegalArgumentException e) {
                    break;
                }
            }
        }
        s.issues.add(new ParseIssue(1, 0, "Statement period not found"));
    }

    private static List<Row> groupIntoRows(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(
                Comparator.comparingInt(Word::page).thenComparing(Word::y).thenComparing(Word::x));
        List<Row> rows = new ArrayList<>();
        List<Word> current = new ArrayList<>();
        int page = -1;
        float rowY = 0;
        for (Word w : sorted) {
            if (!current.isEmpty()
                    && (w.page() != page || Math.abs(w.y() - rowY) > ROW_TOLERANCE)) {
                rows.add(new Row(page, rowY, current));
                current = new ArrayList<>();
            }
            if (current.isEmpty()) {
                page = w.page();
                rowY = w.y();
            }
            current.add(w);
        }
        if (!current.isEmpty()) rows.add(new Row(page, rowY, current));
        rows.forEach(r -> r.words().sort(Comparator.comparing(Word::x)));
        return rows;
    }

    private static String text(List<Word> words) {
        return words.stream().map(Word::text).collect(Collectors.joining(" "));
    }

    private static String canonical(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(Locale.ROOT)
                .strip();
    }
}
