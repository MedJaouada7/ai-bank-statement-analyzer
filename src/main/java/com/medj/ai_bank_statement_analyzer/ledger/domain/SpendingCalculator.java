package com.medj.ai_bank_statement_analyzer.ledger.domain;

import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.CategoryChange;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.CategoryTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.MerchantTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.MonthTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.PeriodComparison;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.SpendingSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Provides domain-level calculations for spending summaries and period comparisons.
 *
 * <p>Aggregates transaction data by category, merchant, and calendar month, and calculates
 * category-level spending differences between two periods.
 *
 * <p>This class contains no persistence or framework dependencies.
 */
public final class SpendingCalculator {

    /** Category assigned to transactions that have no categorization. */
    public static final String UNCATEGORIZED = "UNCATEGORIZED";

    /** Maximum number of merchants included in a spending summary. */
    private static final int TOP_MERCHANTS = 10;

    /**
     * Accumulates the total amount and transaction count for a particular group.
     *
     * <p>Used internally to aggregate spending by category and merchant.
     */
    private static final class Total {
        private BigDecimal amount = BigDecimal.ZERO;
        private int count;

        /**
         * Adds a transaction amount to the accumulated total.
         *
         * @param value the transaction amount to add
         */
        void add(BigDecimal value) {
            amount = amount.add(value);
            count++;
        }
    }

    /**
     * Comparator that orders aggregated totals by amount descending.
     *
     * <p>When two totals have the same amount, their keys are ordered alphabetically to ensure
     * deterministic results.
     */
    private static final Comparator<Map.Entry<String, Total>> BIGGEST_FIRST =
            (a, b) -> {
                int byAmount = b.getValue().amount.compareTo(a.getValue().amount);
                return byAmount != 0 ? byAmount : a.getKey().compareTo(b.getKey());
            };

    /** Prevents instantiation of this utility class. */
    private SpendingCalculator() {}

    /**
     * Calculates spending statistics from a collection of transaction rows.
     *
     * <p>Transactions with negative amounts are treated as debits (spending), while those with
     * positive amounts are treated as credits (income).
     *
     * <p>Spending is grouped by category and merchant. Monthly totals include both spending and
     * income.
     *
     * <p>Categories and merchants are ordered by spending amount descending, with alphabetical
     * ordering used to break ties. Monthly totals are returned in chronological order.
     *
     * @param rows the transaction rows to aggregate
     * @param from the requested start date, or {@code null} if no lower bound was specified
     * @param to the requested end date, or {@code null} if no upper bound was specified
     * @return the calculated spending summary
     */
    public static SpendingSummary summarize(List<SpendingRow> rows, LocalDate from, LocalDate to) {
        BigDecimal spent = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        int uncategorized = 0;
        Map<String, Total> byCategory = new HashMap<>();
        Map<String, Total> byMerchant = new HashMap<>();
        Map<String, BigDecimal[]> byMonth = new TreeMap<>(); // month -> {spent, received}

        for (SpendingRow row : rows) {
            if (row.category() == null) {
                uncategorized++;
            }
            BigDecimal[] month =
                    byMonth.computeIfAbsent(
                            YearMonth.from(row.date()).toString(),
                            key -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            if (row.amount().signum() < 0) {
                BigDecimal value = row.amount().negate();
                spent = spent.add(value);
                month[0] = month[0].add(value);
                byCategory
                        .computeIfAbsent(
                                row.category() == null ? UNCATEGORIZED : row.category(),
                                key -> new Total())
                        .add(value);
                byMerchant.computeIfAbsent(row.merchant(), key -> new Total()).add(value);
            } else if (row.amount().signum() > 0) {
                received = received.add(row.amount());
                month[1] = month[1].add(row.amount());
            }
        }

        List<CategoryTotal> categories =
                byCategory.entrySet().stream()
                        .sorted(BIGGEST_FIRST)
                        .map(
                                e ->
                                        new CategoryTotal(
                                                e.getKey(),
                                                e.getValue().amount,
                                                e.getValue().count))
                        .toList();
        List<MerchantTotal> merchants =
                byMerchant.entrySet().stream()
                        .sorted(BIGGEST_FIRST)
                        .limit(TOP_MERCHANTS)
                        .map(
                                e ->
                                        new MerchantTotal(
                                                e.getKey(),
                                                e.getValue().amount,
                                                e.getValue().count))
                        .toList();
        List<MonthTotal> months =
                byMonth.entrySet().stream()
                        .map(e -> new MonthTotal(e.getKey(), e.getValue()[0], e.getValue()[1]))
                        .toList();
        return new SpendingSummary(
                from,
                to,
                spent,
                received,
                rows.size(),
                uncategorized,
                categories,
                merchants,
                months);
    }

    /**
     * Compares the category spending totals of two spending summaries.
     *
     * <p>Builds the union of categories present in either summary. If a category is missing from
     * one period, its spending total for that period is treated as zero.
     *
     * <p>The difference is calculated as {@code periodB - periodA}.
     *
     * @param a the spending summary for the first period
     * @param b the spending summary for the second period
     * @return the comparison containing both summaries and their category differences
     */
    public static PeriodComparison compare(SpendingSummary a, SpendingSummary b) {
        Map<String, BigDecimal> totalsA = totals(a);
        Map<String, BigDecimal> totalsB = totals(b);
        Set<String> categories = new TreeSet<>(totalsA.keySet());
        categories.addAll(totalsB.keySet());

        List<CategoryChange> changes =
                categories.stream()
                        .map(
                                category -> {
                                    BigDecimal before =
                                            totalsA.getOrDefault(category, BigDecimal.ZERO);
                                    BigDecimal after =
                                            totalsB.getOrDefault(category, BigDecimal.ZERO);
                                    return new CategoryChange(
                                            category, before, after, after.subtract(before));
                                })
                        .sorted(
                                Comparator.comparing(
                                                (CategoryChange change) ->
                                                        change.difference().abs())
                                        .reversed()
                                        .thenComparing(CategoryChange::category))
                        .toList();
        return new PeriodComparison(a, b, changes);
    }

    /**
     * Extracts the spending total for each category from a spending summary.
     *
     * @param summary the summary whose category totals should be extracted
     * @return a map associating each category name with its spending total
     */
    private static Map<String, BigDecimal> totals(SpendingSummary summary) {
        Map<String, BigDecimal> result = new HashMap<>();
        summary.byCategory().forEach(total -> result.put(total.category(), total.total()));
        return result;
    }
}
